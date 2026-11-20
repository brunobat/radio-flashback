package com.brunobat.rucmemory.processing.model;

/**
 * The unit of work that moves a file from one {@link Stage} to the next; recorded when that work fails.
 */
public enum Step {
    TRANSCRIBE,
    SEGMENT,
    ANALYSE
}
