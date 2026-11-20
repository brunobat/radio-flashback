package com.brunobat.rucmemory.state;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.audio.AudioFormat;
import com.brunobat.rucmemory.stt.Transcript;
import com.brunobat.rucmemory.stt.TranscriptPiece;

import tools.jackson.databind.json.JsonMapper;

class StateStoreTest {

    @TempDir
    Path dir;

    private final StateStore store = new StateStore(JsonMapper.builder().build());

    @Test
    void stateRoundTrips() {
        Instant now = Instant.parse("2026-11-20T10:00:00Z");
        FileState state = FileState.pending("2004/20040316000011.wav", "20040316000011.wav", now)
                .started(now)
                .withFormat(AudioFormat.MP3, now)
                .failed(Step.TRANSCRIBE, "unsupported or unreadable audio", now);

        store.writeState(dir, state);

        assertEquals(state, store.readState(dir).orElseThrow());
        assertFalse(Files.exists(dir.resolve("state.json.tmp")));
    }

    @Test
    void datesAreWrittenAsIsoText() throws IOException {
        Instant now = Instant.parse("2026-11-20T10:00:00Z");
        store.writeState(dir, FileState.pending("a.wav", "a.wav", now));

        assertTrue(Files.readString(dir.resolve("state.json")).contains("\"2026-11-20T10:00:00Z\""));
    }

    @Test
    void transcriptRoundTrips() {
        Transcript transcript = new Transcript("pt", List.of(new TranscriptPiece(0, 3.5, "Bom dia.")));

        store.writeTranscript(dir, transcript);

        assertEquals(transcript, store.readTranscript(dir).orElseThrow());
    }

    @Test
    void leftoverTemporaryFileDoesNotAffectReads() throws IOException {
        Instant now = Instant.parse("2026-11-20T10:00:00Z");
        FileState state = FileState.pending("a.wav", "a.wav", now);
        store.writeState(dir, state);
        Files.writeString(dir.resolve("state.json.tmp"), "{\"half\":");

        assertEquals(state, store.readState(dir).orElseThrow());
    }

    @Test
    void missingFilesReadAsEmpty() {
        assertTrue(store.readState(dir).isEmpty());
        assertTrue(store.readTranscript(dir).isEmpty());
    }
}
