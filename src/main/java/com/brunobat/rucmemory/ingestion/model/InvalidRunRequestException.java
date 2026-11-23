package com.brunobat.rucmemory.ingestion.model;

/**
 * A run cannot start, for example because the input root does not exist.
 */
public class InvalidRunRequestException extends RuntimeException {

    public InvalidRunRequestException(String message) {
        super(message);
    }
}
