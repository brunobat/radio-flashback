package com.brunobat.rucmemory.processing.repository;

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

import com.brunobat.rucmemory.broadcast.model.AudioFormat;
import com.brunobat.rucmemory.processing.model.FileState;
import com.brunobat.rucmemory.processing.model.Step;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;

import tools.jackson.databind.json.JsonMapper;

class FileStateRepositoryTest {

    @TempDir
    Path dir;

    private final FileStateRepository repository = new FileStateRepository(JsonMapper.builder().build());

    @Test
    void stateRoundTrips() {
        Instant now = Instant.parse("2026-11-20T10:00:00Z");
        FileState state = FileState.pending("2004/20040316000011.wav", "20040316000011.wav", now)
                .started(now)
                .withFormat(AudioFormat.MP3, now)
                .failed(Step.TRANSCRIBE, "unsupported or unreadable audio", now);

        repository.writeState(dir, state);

        assertEquals(state, repository.readState(dir).orElseThrow());
        assertFalse(Files.exists(dir.resolve("state.json.tmp")));
    }

    @Test
    void datesAreWrittenAsIsoText() throws IOException {
        Instant now = Instant.parse("2026-11-20T10:00:00Z");
        repository.writeState(dir, FileState.pending("a.wav", "a.wav", now));

        assertTrue(Files.readString(dir.resolve("state.json")).contains("\"2026-11-20T10:00:00Z\""));
    }

    @Test
    void transcriptRoundTrips() {
        Transcript transcript = new Transcript("pt", List.of(new TranscriptPiece(0, 3.5, "Bom dia.")));

        repository.writeTranscript(dir, transcript);

        assertEquals(transcript, repository.readTranscript(dir).orElseThrow());
    }

    @Test
    void leftoverTemporaryFileDoesNotAffectReads() throws IOException {
        Instant now = Instant.parse("2026-11-20T10:00:00Z");
        FileState state = FileState.pending("a.wav", "a.wav", now);
        repository.writeState(dir, state);
        Files.writeString(dir.resolve("state.json.tmp"), "{\"half\":");

        assertEquals(state, repository.readState(dir).orElseThrow());
    }

    @Test
    void missingFilesReadAsEmpty() {
        assertTrue(repository.readState(dir).isEmpty());
        assertTrue(repository.readTranscript(dir).isEmpty());
    }
}
