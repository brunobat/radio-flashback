package com.brunobat.rucmemory.processing.model;

/**
 * What happened to one broadcast file during a run.
 *
 * @param kind the outcome
 * @param failureReason why the file failed, or {@code null}
 */
public record FileOutcome(Kind kind, String failureReason) {

    public enum Kind {
        /** finished by an earlier run and left untouched */
        ALREADY_DONE,
        /** advanced as far as the pipeline goes */
        PROCESSED,
        /** stopped by an error; the state records where, and the next run resumes from there */
        FAILED
    }

    public static FileOutcome alreadyDone() {
        return new FileOutcome(Kind.ALREADY_DONE, null);
    }

    public static FileOutcome processed() {
        return new FileOutcome(Kind.PROCESSED, null);
    }

    public static FileOutcome failed(String reason) {
        return new FileOutcome(Kind.FAILED, reason);
    }
}
