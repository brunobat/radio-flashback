package com.brunobat.rucmemory.transcription.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class TranscriptTest {

    @Test
    void roundTripsThroughJson() {
        Transcript transcript = new Transcript("pt", List.of(
                new TranscriptPiece(0.0, 4.5, "Rádio Universidade de Coimbra."),
                new TranscriptPiece(4.5, 9.25, "São agora meia-noite.")));
        JsonMapper mapper = JsonMapper.builder().build();

        Transcript read = mapper.readValue(mapper.writeValueAsString(transcript), Transcript.class);

        assertEquals(transcript, read);
    }
}
