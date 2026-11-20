package com.brunobat.rucmemory.ingest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * Finds broadcast files at any depth below an input root.
 */
@ApplicationScoped
public class FileDiscovery {

    private static final Comparator<DiscoveredFile> BY_BROADCAST_TIME = Comparator
            .comparing((DiscoveredFile f) -> f.name().start().toInstant())
            .thenComparing(f -> f.relativePath().toString());

    public DiscoveryResult discover(Path inputRoot) {
        Path root = inputRoot.toAbsolutePath().normalize();
        List<DiscoveredFile> broadcastFiles = new ArrayList<>();
        List<DiscoveryResult.Skipped> skipped = new ArrayList<>();
        // Files.walk does not follow symbolic links, so link cycles cannot loop forever
        try (Stream<Path> paths = Files.walk(root)) {
            paths.filter(Files::isRegularFile).forEach(path -> {
                Path relative = root.relativize(path);
                BroadcastFileName.parse(path.getFileName().toString()).ifPresentOrElse(
                        name -> broadcastFiles.add(new DiscoveredFile(path, relative, name)),
                        () -> skipped.add(new DiscoveryResult.Skipped(relative, DiscoveryResult.INVALID_NAME)));
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read input tree " + root, e);
        }
        broadcastFiles.sort(BY_BROADCAST_TIME);
        skipped.sort(Comparator.comparing(s -> s.relativePath().toString()));
        return new DiscoveryResult(List.copyOf(broadcastFiles), List.copyOf(skipped));
    }
}
