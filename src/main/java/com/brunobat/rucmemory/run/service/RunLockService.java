package com.brunobat.rucmemory.run.service;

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

import jakarta.enterprise.context.ApplicationScoped;

import com.brunobat.rucmemory.processing.model.OutputLayout;
import com.brunobat.rucmemory.run.model.RunInProgressException;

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
     * @throws RunInProgressException when a live run holds the lock on this output root
     */
    public Lock acquire(Path outputRoot) {
        Path file = new OutputLayout(outputRoot).lockFile();
        FileChannel channel = null;
        try {
            Files.createDirectories(outputRoot);
            channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.READ,
                    StandardOpenOption.WRITE);
            FileLock lock;
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException e) {
                // held by another run inside this process
                lock = null;
            }
            if (lock == null) {
                String owner = owner(channel);
                channel.close();
                throw new RunInProgressException("Another run is in progress on " + outputRoot
                        + (owner.isEmpty() ? "" : " (" + owner + ")"));
            }
            channel.truncate(0);
            channel.write(ByteBuffer.wrap(("pid=" + ProcessHandle.current().pid() + " started=" + Instant.now())
                    .getBytes(StandardCharsets.UTF_8)), 0);
            channel.force(false);
            FileChannel held = channel;
            FileLock heldLock = lock;
            return () -> {
                try (held) {
                    heldLock.release();
                } catch (IOException e) {
                    throw new UncheckedIOException("Cannot release " + file, e);
                }
            };
        } catch (IOException e) {
            closeQuietly(channel);
            throw new UncheckedIOException("Cannot lock " + file, e);
        }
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
