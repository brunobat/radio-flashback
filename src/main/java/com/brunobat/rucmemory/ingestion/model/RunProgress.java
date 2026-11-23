package com.brunobat.rucmemory.ingestion.model;

import java.nio.file.Path;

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
