package com.brunobat.rucmemory.stt;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

class TranscriptTest {

    @Test
    void roundTripsThroughJson() throws Exception {
        Transcript transcript = new Transcript("pt", List.of(
                new TranscriptPiece(0.0, 4.5, "Rádio Universidade de Coimbra."),
                new TranscriptPiece(4.5, 9.25, "São agora meia-noite.")));
        ObjectMapper mapper = new ObjectMapper();

        Transcript read = mapper.readValue(mapper.writeValueAsString(transcript), Transcript.class);

        assertEquals(transcript, read);
    }
}
