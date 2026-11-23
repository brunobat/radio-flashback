package com.brunobat.rucmemory.ingestion.model;

import java.time.Instant;

/**
 * Processing state of one broadcast file, persisted as {@code state.json} so a run can resume where it stopped.
 *
 * @param sourceFile path of the audio file relative to the input root
 * @param originalFilename file name as found on disk
 * @param detectedFormat audio format read from the content, once known
 * @param stage last completed stage
 * @param status whether work is ongoing, failed or finished
 * @param lastError most recent failure, if any
 * @param attempts how many times processing of this file has been started
 * @param updatedAt when this state was last written
 */
public record FileState(String sourceFile, String originalFilename, AudioFormat detectedFormat, Stage stage,
        Status status, FileError lastError, int attempts, Instant updatedAt) {

    public record FileError(Step step, String message, Instant at) {
    }

    public static FileState pending(String sourceFile, String originalFilename, Instant now) {
        return new FileState(sourceFile, originalFilename, null, Stage.PENDING, Status.IN_PROGRESS, null, 0, now);
    }

    public FileState withFormat(AudioFormat format, Instant now) {
        return new FileState(sourceFile, originalFilename, format, stage, status, lastError, attempts, now);
    }

    public FileState completed(Stage reached, Instant now) {
        Status next = reached == Stage.ANALYZED ? Status.DONE : Status.IN_PROGRESS;
        return new FileState(sourceFile, originalFilename, detectedFormat, reached, next, null, attempts, now);
    }

    public FileState failed(Step step, String message, Instant now) {
        return new FileState(sourceFile, originalFilename, detectedFormat, stage, Status.FAILED,
                new FileError(step, message, now), attempts, now);
    }

    /** Back to an earlier stage, because the outputs of the later ones are no longer on disk. */
    public FileState reopened(Stage resumeAfter, Instant now) {
        return new FileState(sourceFile, originalFilename, detectedFormat, resumeAfter, Status.IN_PROGRESS, null,
                attempts, now);
    }

    public FileState started(Instant now) {
        return new FileState(sourceFile, originalFilename, detectedFormat, stage, Status.IN_PROGRESS, lastError,
                attempts + 1, now);
    }
}
