package com.brunobat.rucmemory.broadcast.model;

import java.nio.file.Path;

/**
 * A broadcast file found under the input root.
 *
 * @param path absolute location of the audio file
 * @param relativePath location relative to the input root
 * @param name parsed file name
 */
public record DiscoveredFile(Path path, Path relativePath, BroadcastFileName name) {
}
