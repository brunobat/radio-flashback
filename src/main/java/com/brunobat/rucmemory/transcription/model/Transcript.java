package com.brunobat.rucmemory.transcription.model;

import java.util.List;

/**
 * @param language language detected by speech-to-text, e.g. {@code pt}
 * @param pieces transcribed pieces in time order
 */
public record Transcript(String language, List<TranscriptPiece> pieces) {

    public Transcript {
        pieces = List.copyOf(pieces);
    }
}
