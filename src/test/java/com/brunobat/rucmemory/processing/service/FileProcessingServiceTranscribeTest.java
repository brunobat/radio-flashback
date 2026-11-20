package com.brunobat.rucmemory.processing.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.model.BlockType;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;
import com.brunobat.rucmemory.broadcast.model.AudioFormat;
import com.brunobat.rucmemory.processing.model.FileState;
import com.brunobat.rucmemory.processing.model.Stage;
import com.brunobat.rucmemory.processing.model.Status;
import com.brunobat.rucmemory.processing.model.Step;
import com.brunobat.rucmemory.processing.repository.FileStateRepository;
import com.brunobat.rucmemory.run.model.RunResult;
import com.brunobat.rucmemory.run.service.RunService;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.model.TranscriptionException;
import com.brunobat.rucmemory.transcription.service.SpeechToTextService;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class FileProcessingServiceTranscribeTest {

    private static final byte[] MP3 = { 'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0 };
    private static final Transcript THREE_PIECES = new Transcript("pt", List.of(
            new TranscriptPiece(0, 4.5, "Rádio Universidade de Coimbra."),
            new TranscriptPiece(4.5, 9.25, "São agora meia-noite."),
            new TranscriptPiece(9.25, 15, "Noticiário RUC.")));

    @InjectMock
    SpeechToTextService speechToText;

    @InjectMock
    SegmentationAgentService segmentation;

    @InjectMock
    AnalysisAgentService analysis;

    @Inject
    RunService runService;

    @Inject
    FileStateRepository repository;

    @TempDir
    Path tmp;

    @BeforeEach
    void laterStagesSucceed() {
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(new AnalysisReply("", "", List.of(), "",
                "MUSIC", "", List.of(), "", false, ""));
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(new SegmentPlan(
                List.of(new PlannedSegment(0, 15, BlockType.PROGRAM, true, true))));
    }

    private static void assertTranscribed(FileState state) {
        assertTrue(state.stage().compareTo(Stage.TRANSCRIBED) >= 0, state.toString());
    }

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

        RunResult result = runService.run(in, output());

        assertEquals(1, result.processed());
        Path dir = fileDir("2004/20040316000011");
        assertEquals(THREE_PIECES, repository.readTranscript(dir).orElseThrow());
        FileState state = repository.readState(dir).orElseThrow();
        assertTranscribed(state);
        assertEquals(AudioFormat.MP3, state.detectedFormat());
        assertNull(state.lastError());
    }

    @Test
    void corruptFileFailsAndTheNextFileStillCompletes() throws Exception {
        Path in = input();
        Files.writeString(in.resolve("20040316000011.wav"), "not audio");
        Files.write(in.resolve("20040316010011.wav"), MP3);
        when(speechToText.transcribe(any(), any())).thenReturn(THREE_PIECES);

        RunResult result = runService.run(in, output());

        assertEquals(List.of(new RunResult.FailedFile(Path.of("20040316000011.wav"),
                FileProcessingService.UNSUPPORTED_AUDIO)), result.failed());
        FileState failed = repository.readState(fileDir("20040316000011")).orElseThrow();
        assertEquals(Status.FAILED, failed.status());
        assertEquals(Step.TRANSCRIBE, failed.lastError().step());
        assertTranscribed(repository.readState(fileDir("20040316010011")).orElseThrow());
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

        RunResult firstRun = runService.run(in, output());
        RunResult secondRun = runService.run(in, output());

        assertEquals(List.of(new RunResult.FailedFile(Path.of("20040316010011.wav"), "Whisper unavailable")),
                firstRun.failed());
        assertEquals(List.of(), secondRun.failed());
        verify(speechToText, times(1)).transcribe(eq(first), any());
        verify(speechToText, times(2)).transcribe(eq(second), any());
        FileState retried = repository.readState(fileDir("20040316010011")).orElseThrow();
        assertTranscribed(retried);
        assertEquals(2, retried.attempts());
    }

    @Test
    void interruptedFileWithTranscriptOnDiskIsNotTranscribedAgain() throws Exception {
        Path in = input();
        Files.write(in.resolve("20040316000011.wav"), MP3);
        Path dir = fileDir("20040316000011");
        // as left by a process killed after writing the transcript but before recording the stage
        repository.writeState(dir, FileState.pending("20040316000011.wav", "20040316000011.wav", Instant.now())
                .started(Instant.now()));
        repository.writeTranscript(dir, THREE_PIECES);

        RunResult result = runService.run(in, output());

        assertEquals(List.of(), result.failed());
        verify(speechToText, never()).transcribe(any(), any());
        assertTranscribed(repository.readState(dir).orElseThrow());
    }
}
