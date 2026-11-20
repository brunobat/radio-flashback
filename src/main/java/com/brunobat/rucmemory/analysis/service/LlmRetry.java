package com.brunobat.rucmemory.analysis.service;

import java.util.function.Supplier;

import org.jboss.logging.Logger;

/**
 * Calls a model again when it fails or answers with something unusable.
 */
public final class LlmRetry {

    private static final Logger LOG = Logger.getLogger(LlmRetry.class);

    private LlmRetry() {
    }

    /**
     * @param retries how many extra attempts follow a failed first one
     * @param what short description used in log lines and the final error
     * @return the first successful result
     * @throws UnusableAfterRetriesException when every attempt failed, carrying the last cause
     */
    public static <T> T call(int retries, String what, Supplier<T> attempt) {
        RuntimeException last = null;
        int attempts = Math.max(0, retries) + 1;
        for (int i = 1; i <= attempts; i++) {
            try {
                return attempt.get();
            } catch (RuntimeException e) {
                last = e;
                LOG.debugf("%s: attempt %d of %d failed: %s", what, i, attempts, e.getMessage());
            }
        }
        throw new UnusableAfterRetriesException(what + " failed after " + attempts + " attempts: "
                + (last.getMessage() != null ? last.getMessage() : last.toString()), last);
    }

    public static class UnusableAfterRetriesException extends RuntimeException {
        UnusableAfterRetriesException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
