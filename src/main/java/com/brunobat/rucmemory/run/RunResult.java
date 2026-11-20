package com.brunobat.rucmemory.run;

import java.nio.file.Path;
import java.util.List;

import com.brunobat.rucmemory.ingest.DiscoveryResult;

/**
 * Summary of one ingestion run.
 *
 * @param processed files worked on during this run (completed or failed)
 * @param alreadyDone files completed by an earlier run and left untouched
 * @param skippedInvalid files ignored because of their name
 * @param failed files that failed during this run, with the reason
 */
public record RunResult(int processed, int alreadyDone, List<DiscoveryResult.Skipped> skippedInvalid,
        List<FailedFile> failed) {

    public record FailedFile(Path relativePath, String reason) {
    }
}
