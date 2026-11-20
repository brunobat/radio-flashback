package com.brunobat.rucmemory.broadcast.model;

import java.nio.file.Path;
import java.util.List;

/**
 * Outcome of walking the input tree.
 *
 * @param broadcastFiles valid broadcast files, ordered by the time in their name
 * @param skipped inputs left out, each with its reason: an invalid name, an unreadable file or folder, a
 *        symbolic link loop or a duplicate of an earlier file
 */
public record DiscoveryResult(List<DiscoveredFile> broadcastFiles, List<Skipped> skipped) {

    public static final String INVALID_NAME = "invalid name";

    public record Skipped(Path relativePath, String reason) {
    }
}
