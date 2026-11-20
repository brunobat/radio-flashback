package com.brunobat.rucmemory.transcription.model;

/**
 * A stretch of speech with its offsets, in seconds from the start of the file.
 */
public record TranscriptPiece(double startSecond, double endSecond, String text) {
}
