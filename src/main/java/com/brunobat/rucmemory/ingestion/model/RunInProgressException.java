package com.brunobat.rucmemory.ingestion.model;

/**
 * Another run, in this process or another one, is working on the same output root.
 */
public class RunInProgressException extends InvalidRunRequestException {

    public RunInProgressException(String message) {
        super(message);
    }
}
