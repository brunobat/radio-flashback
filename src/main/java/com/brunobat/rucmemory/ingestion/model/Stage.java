package com.brunobat.rucmemory.ingestion.model;

/**
 * The furthest processing stage a broadcast file has completed, in order.
 */
public enum Stage {
    PENDING,
    TRANSCRIBED,
    SEGMENTED,
    ANALYZED
}
