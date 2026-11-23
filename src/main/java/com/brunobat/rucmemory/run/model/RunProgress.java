package com.brunobat.rucmemory.run.model;

import java.nio.file.Path;

import com.brunobat.rucmemory.broadcast.model.DiscoveryResult;
import com.brunobat.rucmemory.processing.model.FileOutcome;

/**
 * Notified as a run advances, so its status can be followed while it is still going.
 */
public interface RunProgress {

    RunProgress NONE = new RunProgress() {
    };

    default void discovered(DiscoveryResult result) {
    }

    default void fileStarted(Path relativePath) {
    }

    default void fileFinished(Path relativePath, FileOutcome outcome) {
    }
}
