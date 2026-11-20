package com.brunobat.rucmemory.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.audio.AudioFormat;
import com.brunobat.rucmemory.run.RunOrchestrator;
import com.brunobat.rucmemory.run.RunResult;
import com.brunobat.rucmemory.state.FileState;
import com.brunobat.rucmemory.state.Stage;
import com.brunobat.rucmemory.state.StateStore;
import com.brunobat.rucmemory.state.Status;
import com.brunobat.rucmemory.state.Step;
import com.brunobat.rucmemory.stt.SpeechToTextService;
import com.brunobat.rucmemory.stt.Transcript;
import com.brunobat.rucmemory.stt.TranscriptPiece;
import com.brunobat.rucmemory.stt.TranscriptionException;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class FileProcessorTranscribeTest {

    private static final byte[] MP3 = { 'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0 };
    private static final Transcript THREE_PIECES = new Transcript("pt", List.of(
            new TranscriptPiece(0, 4.5, "Rádio Universidade de Coimbra."),
            new TranscriptPiece(4.5, 9.25, "São agora meia-noite."),
            new TranscriptPiece(9.25, 15, "Noticiário RUC.")));

    @InjectMock
    SpeechToTextService speechToText;

    @Inject
    RunOrchestrator orchestrator;

    @Inject
    StateStore store;

    @TempDir
    Path tmp;

    private Path input() throws IOException {
        return Files.createDirectories(tmp.resolve("in"));
    }

    private Path output() {
        return tmp.resolve("out");
    }

    private Path fileDir(String relativeNoExt) {
        return output().resolve("files").resolve(relativeNoExt);
    }

    @Test
    void transcriptIsPersistedUnchangedBeforeTheStageCompletes() throws Exception {
        Path in = input();
        Files.createDirectories(in.resolve("2004"));
        Files.write(in.resolve("2004/20040316000011.wav"), MP3);
        when(speechToText.transcribe(any(), eq(AudioFormat.MP3))).thenReturn(THREE_PIECES);

        RunResult result = orchestrator.run(in, output());

        assertEquals(1, result.processed());
        Path dir = fileDir("2004/20040316000011");
        assertEquals(THREE_PIECES, store.readTranscript(dir).orElseThrow());
        FileState state = store.readState(dir).orElseThrow();
        assertEquals(Stage.TRANSCRIBED, state.stage());
        assertEquals(AudioFormat.MP3, state.detectedFormat());
        assertNull(state.lastError());
    }

    @Test
    void corruptFileFailsAndTheNextFileStillCompletes() throws Exception {
        Path in = input();
        Files.writeString(in.resolve("20040316000011.wav"), "not audio");
        Files.write(in.resolve("20040316010011.wav"), MP3);
        when(speechToText.transcribe(any(), any())).thenReturn(THREE_PIECES);

        RunResult result = orchestrator.run(in, output());

        assertEquals(List.of(new RunResult.FailedFile(Path.of("20040316000011.wav"),
                FileProcessor.UNSUPPORTED_AUDIO)), result.failed());
        FileState failed = store.readState(fileDir("20040316000011")).orElseThrow();
        assertEquals(Status.FAILED, failed.status());
        assertEquals(Step.TRANSCRIBE, failed.lastError().step());
        assertEquals(Stage.TRANSCRIBED, store.readState(fileDir("20040316010011")).orElseThrow().stage());
    }

    @Test
    void rerunSkipsTranscribedFilesAndRetriesFailedOnes() throws Exception {
        Path in = input();
        Files.write(in.resolve("20040316000011.wav"), MP3);
        Files.write(in.resolve("20040316010011.wav"), MP3);
        Path first = in.resolve("20040316000011.wav");
        Path second = in.resolve("20040316010011.wav");
        when(speechToText.transcribe(eq(first), any())).thenReturn(THREE_PIECES);
        when(speechToText.transcribe(eq(second), any()))
                .thenThrow(new TranscriptionException("Whisper unavailable"))
                .thenReturn(THREE_PIECES);

        RunResult firstRun = orchestrator.run(in, output());
        RunResult secondRun = orchestrator.run(in, output());

        assertEquals(List.of(new RunResult.FailedFile(Path.of("20040316010011.wav"), "Whisper unavailable")),
                firstRun.failed());
        assertEquals(List.of(), secondRun.failed());
        verify(speechToText, times(1)).transcribe(eq(first), any());
        verify(speechToText, times(2)).transcribe(eq(second), any());
        FileState retried = store.readState(fileDir("20040316010011")).orElseThrow();
        assertEquals(Stage.TRANSCRIBED, retried.stage());
        assertEquals(2, retried.attempts());
    }

    @Test
    void interruptedFileWithTranscriptOnDiskIsNotTranscribedAgain() throws Exception {
        Path in = input();
        Files.write(in.resolve("20040316000011.wav"), MP3);
        Path dir = fileDir("20040316000011");
        // as left by a process killed after writing the transcript but before recording the stage
        store.writeState(dir, FileState.pending("20040316000011.wav", "20040316000011.wav", Instant.now())
                .started(Instant.now()));
        store.writeTranscript(dir, THREE_PIECES);

        RunResult result = orchestrator.run(in, output());

        assertEquals(List.of(), result.failed());
        verify(speechToText, never()).transcribe(any(), any());
        assertEquals(Stage.TRANSCRIBED, store.readState(dir).orElseThrow().stage());
    }
}
