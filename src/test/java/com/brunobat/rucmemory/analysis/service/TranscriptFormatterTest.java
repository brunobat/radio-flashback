package com.brunobat.rucmemory.analysis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.brunobat.rucmemory.broadcast.model.BroadcastFileName;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;

class TranscriptFormatterTest {

    private static final Transcript TRANSCRIPT = new Transcript("pt", List.of(
            new TranscriptPiece(0, 4.5, "Rádio Universidade de Coimbra."),
            new TranscriptPiece(4.5, 300, "Bom dia."),
            new TranscriptPiece(300, 305.25, "São agora 2 da manhã.")));

    @Test
    void timeCodedLinesUseSecondsFromTheFileStart() {
        assertEquals("""
                [0.0-4.5] Rádio Universidade de Coimbra.
                [4.5-300.0] Bom dia.
                [300.0-305.3] São agora 2 da manhã.""", TranscriptFormatter.timeCoded(TRANSCRIPT.pieces()));
    }

    @Test
    void clockTimedLinesUseTheFileNameTime() {
        BroadcastFileName name = BroadcastFileName.parse("20040316000011.wav").orElseThrow();

        assertEquals("[00:05:11] São agora 2 da manhã.",
                TranscriptFormatter.clockTimed(TRANSCRIPT.pieces().subList(2, 3), name));
    }

    @Test
    void everyPieceFallsInExactlyOneSlice() {
        assertEquals(TRANSCRIPT.pieces().subList(0, 2), TranscriptFormatter.slice(TRANSCRIPT, 0, 300, false));
        assertEquals(TRANSCRIPT.pieces().subList(2, 3), TranscriptFormatter.slice(TRANSCRIPT, 300, 301, true));
    }

    @Test
    void durationIsTheLastEndRoundedUp() {
        assertEquals(306, TranscriptFormatter.durationSeconds(TRANSCRIPT));
        assertEquals(0, TranscriptFormatter.durationSeconds(new Transcript("pt", List.of())));
    }
}
