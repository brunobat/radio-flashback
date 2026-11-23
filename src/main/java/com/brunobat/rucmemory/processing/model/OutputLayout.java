package com.brunobat.rucmemory.processing.model;

import java.nio.file.Path;

import com.brunobat.rucmemory.broadcast.model.DiscoveredFile;

/**
 * Where outputs live under the output root. Per-file folders mirror the input tree, e.g.
 * {@code <in>/2004/03/20040316000011.wav} maps to {@code <out>/files/2004/03/20040316000011/}.
 */
public record OutputLayout(Path outputRoot) {

    public Path fileDir(DiscoveredFile file) {
        Path parent = file.relativePath().getParent();
        Path files = filesDir();
        return (parent == null ? files : files.resolve(parent)).resolve(file.name().baseName());
    }

    /** Root of the per-file folders, mirroring the input tree. */
    public Path filesDir() {
        return outputRoot.resolve("files");
    }

    public Path csvDir() {
        return outputRoot.resolve("csv");
    }

    public Path lockFile() {
        return outputRoot.resolve(".lock");
    }
}
