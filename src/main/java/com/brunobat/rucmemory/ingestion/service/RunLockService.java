package com.brunobat.rucmemory.ingestion.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

import jakarta.enterprise.context.ApplicationScoped;

import com.brunobat.rucmemory.ingestion.model.OutputLayout;
import com.brunobat.rucmemory.ingestion.model.RunInProgressException;

/**
 * Allows one run at a time per output root, across processes: the batch command and the server exclude each other.
 * <p>
 * Exclusion relies on an operating-system lock on {@code <output>/.lock}, which the system drops when its owner exits,
 * however it exits; a lock file left behind by a dead process is therefore simply taken over. The file records the
 * owner's PID and start time only to say who holds the lock. It is never deleted, since removing a lock file while
 * another process opens it would let two runs lock different files.
 */
@ApplicationScoped
public class RunLockService {

    /** A held lock; closing it lets the next run start. */
    public interface Lock extends AutoCloseable {
        @Override
        void close();
    }

    /**
     * Output roots locked by this process, keyed by the real path of their lock file, with the owner description.
     * Shared by every instance: on POSIX systems closing any channel on a locked file drops every lock this process
     * holds on it, so a second attempt from this process must be refused here, without opening the file at all.
     */
    private static final ConcurrentMap<Path, String> HELD_BY_THIS_PROCESS = new ConcurrentHashMap<>();

    /**
     * @throws RunInProgressException when a live run holds the lock on this output root
     */
    public Lock acquire(Path outputRoot) {
        Path file;
        try {
            Files.createDirectories(outputRoot);
            file = new OutputLayout(outputRoot.toRealPath()).lockFile();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create " + outputRoot, e);
        }
        String owner = "pid=" + ProcessHandle.current().pid() + " started=" + Instant.now();
        String holder = HELD_BY_THIS_PROCESS.putIfAbsent(file, owner);
        if (holder != null) {
            throw inProgress(outputRoot, holder);
        }
        FileChannel channel = null;
        try {
            channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ,
                    StandardOpenOption.WRITE);
            FileLock lock;
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException e) {
                // locked in this process by something other than this service
                lock = null;
            }
            if (lock == null) {
                String other = owner(channel);
                channel.close();
                HELD_BY_THIS_PROCESS.remove(file);
                throw inProgress(outputRoot, other);
            }
            channel.truncate(0);
            channel.write(ByteBuffer.wrap(owner.getBytes(StandardCharsets.UTF_8)), 0);
            channel.force(false);
            FileChannel held = channel;
            FileLock heldLock = lock;
            return () -> {
                try (held) {
                    heldLock.release();
                } catch (IOException e) {
                    throw new UncheckedIOException("Cannot release " + file, e);
                } finally {
                    HELD_BY_THIS_PROCESS.remove(file);
                }
            };
        } catch (IOException e) {
            closeQuietly(channel);
            HELD_BY_THIS_PROCESS.remove(file);
            throw new UncheckedIOException("Cannot lock " + file, e);
        }
    }

    private static RunInProgressException inProgress(Path outputRoot, String owner) {
        return new RunInProgressException("Another run is in progress on " + outputRoot
                + (owner.isEmpty() ? "" : " (" + owner + ")"));
    }

    private static String owner(FileChannel channel) {
        try {
            ByteBuffer buffer = ByteBuffer.allocate(200);
            int read = channel.read(buffer, 0);
            return read <= 0 ? "" : new String(buffer.array(), 0, read, StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            return "";
        }
    }

    private static void closeQuietly(FileChannel channel) {
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException ignored) {
                // the original failure is the one worth reporting
            }
        }
    }
}
