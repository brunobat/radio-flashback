package com.brunobat.rucmemory.ingest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystemLoopException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * Finds broadcast files at any depth below an input root. Symbolic links to files and folders are followed;
 * a link that loops back onto one of its parents, and any file or folder that cannot be read, is reported as
 * skipped while the walk carries on.
 */
@ApplicationScoped
public class FileDiscovery {

    public static final String LINK_LOOP = "symbolic link loop";
    public static final String UNREADABLE = "unreadable";

    private static final Comparator<DiscoveredFile> BY_BROADCAST_TIME = Comparator
            .comparing((DiscoveredFile f) -> f.name().start().toInstant())
            .thenComparing(f -> f.relativePath().toString());

    public DiscoveryResult discover(Path inputRoot) {
        Path root = realPath(inputRoot);
        List<DiscoveredFile> broadcastFiles = new ArrayList<>();
        List<DiscoveryResult.Skipped> skipped = new ArrayList<>();
        try {
            Files.walkFileTree(root, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE,
                    new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                            if (attrs.isRegularFile()) {
                                Path relative = root.relativize(file);
                                BroadcastFileName.parse(file.getFileName().toString()).ifPresentOrElse(
                                        name -> broadcastFiles.add(new DiscoveredFile(file, relative, name)),
                                        () -> skipped.add(
                                                new DiscoveryResult.Skipped(relative, DiscoveryResult.INVALID_NAME)));
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFileFailed(Path file, IOException exc) {
                            // an unreadable folder must not hide the rest of the archive
                            String reason = exc instanceof FileSystemLoopException ? LINK_LOOP : UNREADABLE;
                            skipped.add(new DiscoveryResult.Skipped(root.relativize(file), reason));
                            return FileVisitResult.CONTINUE;
                        }
                    });
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read input tree " + root, e);
        }
        broadcastFiles.sort(BY_BROADCAST_TIME);
        skipped.sort(Comparator.comparing(s -> s.relativePath().toString()));
        return new DiscoveryResult(List.copyOf(broadcastFiles), List.copyOf(skipped));
    }

    private static Path realPath(Path inputRoot) {
        try {
            // a symbolic link given as the root is resolved so the walk descends into its target
            return inputRoot.toRealPath();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot resolve input root " + inputRoot, e);
        }
    }
}
