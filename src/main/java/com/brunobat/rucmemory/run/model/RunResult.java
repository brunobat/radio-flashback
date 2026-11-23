package com.brunobat.rucmemory.run.model;

import java.nio.file.Path;
import java.util.List;

import com.brunobat.rucmemory.broadcast.model.DiscoveryResult;

/**
 * Summary of one ingestion run.
 *
 * @param processed files worked on during this run (completed or failed)
 * @param alreadyDone files completed by an earlier run and left untouched
 * @param skipped inputs ignored by discovery, each with its reason
 * @param failed files that failed during this run, with the reason
 */
public record RunResult(int processed, int alreadyDone, List<DiscoveryResult.Skipped> skipped,
        List<FailedFile> failed, int exportedRows, Path csvDir) {

    /** Inputs skipped because their name is not a broadcast file name. */
    public long skippedInvalidName() {
        return skipped.stream().filter(s -> DiscoveryResult.INVALID_NAME.equals(s.reason())).count();
    }

    /** Inputs skipped for any other reason, such as being unreadable or a duplicate. */
    public long skippedOther() {
        return skipped.size() - skippedInvalidName();
    }

    public record FailedFile(Path relativePath, String reason) {
    }
}
