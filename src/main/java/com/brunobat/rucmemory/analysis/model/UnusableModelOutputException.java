package com.brunobat.rucmemory.analysis.model;

/**
 * A model answer that parsed but breaks the rules of the expected output, such as overlapping segments or an unknown
 * category. It is retried like any other failed call.
 */
public class UnusableModelOutputException extends RuntimeException {

    public UnusableModelOutputException(String message) {
        super(message);
    }
}
