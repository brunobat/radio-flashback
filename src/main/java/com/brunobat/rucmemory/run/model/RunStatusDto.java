package com.brunobat.rucmemory.run.model;

import java.time.Instant;
import java.util.List;

/**
 * Status of a run started through the REST API.
 *
 * @param currentFile file being processed, while running
 * @param exportedRows rows in {@code programs.csv} after the run, once completed
 * @param error why the run could not run, when it failed
 */
public record RunStatusDto(String runId, RunStatus status, Instant startedAt, Instant finishedAt, String currentFile,
        int processed, int alreadyDone, long skippedInvalidName, long skippedOther, List<FailedFileDto> failed,
        Integer exportedRows, String error) {

    public record FailedFileDto(String file, String reason) {
    }
}
