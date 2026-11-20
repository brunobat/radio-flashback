package com.brunobat.rucmemory.processing.model;

/**
 * The furthest processing stage a broadcast file has completed, in order.
 */
public enum Stage {
    PENDING,
    TRANSCRIBED,
    SEGMENTED,
    ANALYZED
}
