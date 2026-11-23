package com.brunobat.rucmemory.ingestion.service;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;

import com.brunobat.rucmemory.ingestion.model.BroadcastFileName;
import com.brunobat.rucmemory.ingestion.model.DiscoveredFile;
import com.brunobat.rucmemory.ingestion.model.DiscoveryResult;

/**
 * Finds broadcast files at any depth below an input root. Symbolic links to files and folders are followed;
 * a link that loops back onto one of its parents, and any file or folder that cannot be read, is reported as
 * skipped while the walk carries on.
 */
@ApplicationScoped
public class FileDiscoveryService {

    public static final String LINK_LOOP = "symbolic link loop";
    public static final String UNREADABLE = "unreadable";
    public static final String DUPLICATE_OF = "duplicate of ";

    private static final Comparator<DiscoveredFile> BY_BROADCAST_TIME = Comparator
            .comparing((DiscoveredFile f) -> f.name().start().toInstant())
            .thenComparing(f -> f.relativePath().toString());

    public DiscoveryResult discover(Path inputRoot) {
        return discover(inputRoot, null);
    }

    /**
     * @param excluded a folder never to descend into, typically the output root when it sits inside the input tree,
     *        so that generated files are not reported on every run; may be {@code null} or not exist yet
     */
    public DiscoveryResult discover(Path inputRoot, Path excluded) {
        // a symbolic link given as the root is resolved so the walk descends into its target
        Path root = realPath(inputRoot);
        Path skipDir = excluded != null && Files.isDirectory(excluded) ? realPath(excluded) : null;
        List<DiscoveredFile> broadcastFiles = new ArrayList<>();
        List<DiscoveryResult.Skipped> skipped = new ArrayList<>();
        try {
            Files.walkFileTree(root, EnumSet.of(FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE,
                    new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                            return skipDir != null && realPath(dir).equals(skipDir) ? FileVisitResult.SKIP_SUBTREE
                                    : FileVisitResult.CONTINUE;
                        }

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
        List<DiscoveredFile> unique = withoutDuplicates(broadcastFiles, skipped);
        skipped.sort(Comparator.comparing(s -> s.relativePath().toString()));
        return new DiscoveryResult(unique, List.copyOf(skipped));
    }

    /**
     * Links can make one recording reachable under several paths; only the first one in broadcast order is kept,
     * so the same audio is never processed or exported twice.
     */
    private static List<DiscoveredFile> withoutDuplicates(List<DiscoveredFile> sorted,
            List<DiscoveryResult.Skipped> skipped) {
        Map<Path, DiscoveredFile> firstByRealPath = new HashMap<>();
        List<DiscoveredFile> unique = new ArrayList<>();
        for (DiscoveredFile file : sorted) {
            DiscoveredFile first = firstByRealPath.putIfAbsent(realPath(file.path()), file);
            if (first == null) {
                unique.add(file);
            } else {
                skipped.add(new DiscoveryResult.Skipped(file.relativePath(), DUPLICATE_OF + first.relativePath()));
            }
        }
        return List.copyOf(unique);
    }

    private static Path realPath(Path inputRoot) {
        try {
            return inputRoot.toRealPath();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot resolve " + inputRoot, e);
        }
    }
}
