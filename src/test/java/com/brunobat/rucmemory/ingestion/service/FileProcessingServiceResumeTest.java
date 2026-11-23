package com.brunobat.rucmemory.ingestion.service;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;
import com.brunobat.rucmemory.ingestion.model.FileState;
import com.brunobat.rucmemory.ingestion.model.RunResult;
import com.brunobat.rucmemory.ingestion.model.Stage;
import com.brunobat.rucmemory.ingestion.model.Status;
import com.brunobat.rucmemory.ingestion.model.Step;
import com.brunobat.rucmemory.ingestion.repository.FileStateRepository;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.service.SpeechToTextService;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class FileProcessingServiceResumeTest {

    private static final byte[] MP3 = { 'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0 };

    private static final String FIRST = "2004-03-16T00:00:11+00:00";
    private static final String SECOND = "2004-03-16T00:20:11+00:00";
    private static final String THIRD = "2004-03-16T00:40:11+00:00";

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

    @Test
    void failureInTheSecondSegmentResumesThereWithoutTranscribingAgain() throws Exception {
        Path in = Files.createDirectories(tmp.resolve("in"));
        Path audio = in.resolve("20040316000011.wav");
        Files.write(audio, MP3);
        Path out = tmp.resolve("out");
        Path dir = out.resolve("files/20040316000011");
        when(speechToText.transcribe(any(), any())).thenReturn(new Transcript("pt", List.of(
                new TranscriptPiece(0, 60, "Primeiro programa."),
                new TranscriptPiece(1200, 1260, "Segundo programa."),
                new TranscriptPiece(2400, 2460, "Terceiro programa."))));
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(new SegmentPlan(List.of(
                new PlannedSegment(0, 1200, PROGRAM, true, false),
                new PlannedSegment(1200, 2400, PROGRAM, false, false),
                new PlannedSegment(2400, 3600, PROGRAM, false, true))));
        AnalysisReply ok = new AnalysisReply("", "", List.of(), "", "MISC", "", List.of(), "", false, "");
        AtomicBoolean modelDown = new AtomicBoolean(true);
        when(analysis.analyse(any(), any(), any(), any())).thenAnswer(call -> {
            if (SECOND.equals(call.getArgument(1)) && modelDown.get()) {
                throw new IllegalStateException("Ollama is not reachable");
            }
            return ok;
        });

        RunResult first = runService.run(in, out);

        assertEquals(1, first.failed().size());
        FileState failed = repository.readState(dir).orElseThrow();
        assertEquals(Status.FAILED, failed.status());
        assertEquals(Step.ANALYSE, failed.lastError().step());
        assertEquals(1, repository.readAnalysis(dir).orElseThrow().segments().size());

        modelDown.set(false);
        clearInvocations(speechToText, segmentation, analysis);
        RunResult second = runService.run(in, out);

        assertEquals(List.of(), second.failed());
        verify(speechToText, never()).transcribe(any(), any());
        verify(segmentation, never()).segment(any(), anyLong(), any());
        verify(analysis, never()).analyse(any(), eq(FIRST), any(), any());
        verify(analysis, times(1)).analyse(any(), eq(SECOND), any(), any());
        verify(analysis, times(1)).analyse(any(), eq(THIRD), any(), any());
        FileState done = repository.readState(dir).orElseThrow();
        assertEquals(Stage.ANALYZED, done.stage());
        assertEquals(Status.DONE, done.status());
        assertEquals(3, repository.readAnalysis(dir).orElseThrow().segments().size());

        clearInvocations(speechToText, segmentation, analysis);
        RunResult third = runService.run(in, out);

        assertEquals(1, third.alreadyDone());
        assertEquals(0, third.processed());
        verify(speechToText, never()).transcribe(any(), any());
        verify(segmentation, never()).segment(any(), anyLong(), any());
        verify(analysis, never()).analyse(any(), any(), any(), any());
    }

    @Test
    void planWrittenBeforeAnInterruptionIsNotRequestedAgain() throws Exception {
        Path in = Files.createDirectories(tmp.resolve("in"));
        Files.write(in.resolve("20040316000011.wav"), MP3);
        Path dir = tmp.resolve("out/files/20040316000011");
        Transcript transcript = new Transcript("pt", List.of(new TranscriptPiece(0, 60, "Programa.")));
        // as left by a process killed after writing segments.json but before recording the stage
        repository.writeState(dir, FileState.pending("20040316000011.wav", "20040316000011.wav", Instant.now())
                .completed(Stage.TRANSCRIBED, Instant.now()));
        repository.writeTranscript(dir, transcript);
        repository.writeSegments(dir, new SegmentPlan(List.of(new PlannedSegment(0, 3600, PROGRAM, true, true))));
        when(analysis.analyse(any(), any(), any(), any()))
                .thenReturn(new AnalysisReply("", "", List.of(), "", "MISC", "", List.of(), "", false, ""));

        runService.run(in, tmp.resolve("out"));

        verify(speechToText, never()).transcribe(any(), any());
        verify(segmentation, never()).segment(any(), anyLong(), any());
        assertEquals(Status.DONE, repository.readState(dir).orElseThrow().status());
    }

    /** One analysed hour with two programs, as left by a successful run. */
    private Path finishedHour() throws Exception {
        Path in = Files.createDirectories(tmp.resolve("in"));
        Files.write(in.resolve("20040316000011.wav"), MP3);
        when(speechToText.transcribe(any(), any())).thenReturn(new Transcript("pt", List.of(
                new TranscriptPiece(0, 60, "Primeiro programa."),
                new TranscriptPiece(1800, 1860, "Segundo programa."))));
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(new SegmentPlan(List.of(
                new PlannedSegment(0, 1800, PROGRAM, true, false),
                new PlannedSegment(1800, 3600, PROGRAM, false, true))));
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(
                new AnalysisReply("Fora de Órbita", "", List.of(), "", "MISC", "", List.of(), "", false, ""));
        runService.run(in, tmp.resolve("out"));
        clearInvocations(speechToText, segmentation, analysis);
        return in;
    }

    private Path hourDir() {
        return tmp.resolve("out/files/20040316000011");
    }

    @Test
    void deletingSegmentsAndAnalysisRedoesThemWithoutTranscribing() throws Exception {
        Path in = finishedHour();
        Files.delete(hourDir().resolve("segments.json"));
        Files.delete(hourDir().resolve("analysis.json"));

        RunResult result = runService.run(in, tmp.resolve("out"));

        assertEquals(1, result.processed());
        assertEquals(0, result.alreadyDone());
        verify(speechToText, never()).transcribe(any(), any());
        verify(segmentation, times(1)).segment(any(), anyLong(), any());
        verify(analysis, times(2)).analyse(any(), any(), any(), any());
        assertEquals(Status.DONE, repository.readState(hourDir()).orElseThrow().status());
        assertEquals(2, result.exportedRows());
        String programs = Files.readString(tmp.resolve("out/csv/programs.csv"));
        assertTrue(programs.contains("20040316000011-01;20040316000011.wav;PROGRAM;"), programs);
    }

    @Test
    void deletingSegmentsAlsoDropsTheAnalysesBuiltOnThem() throws Exception {
        Path in = finishedHour();
        Files.delete(hourDir().resolve("segments.json"));

        runService.run(in, tmp.resolve("out"));

        verify(segmentation, times(1)).segment(any(), anyLong(), any());
        verify(analysis, times(2)).analyse(any(), any(), any(), any());
    }

    @Test
    void deletingOnlyTheAnalysisRedoesOnlyTheAnalysis() throws Exception {
        Path in = finishedHour();
        Files.delete(hourDir().resolve("analysis.json"));

        runService.run(in, tmp.resolve("out"));

        verify(speechToText, never()).transcribe(any(), any());
        verify(segmentation, never()).segment(any(), anyLong(), any());
        verify(analysis, times(2)).analyse(any(), any(), any(), any());
        assertEquals(Status.DONE, repository.readState(hourDir()).orElseThrow().status());
    }

    @Test
    void deletingTheTranscriptRedoesEverything() throws Exception {
        Path in = finishedHour();
        Files.delete(hourDir().resolve("transcript.json"));

        runService.run(in, tmp.resolve("out"));

        verify(speechToText, times(1)).transcribe(any(), any());
        verify(segmentation, times(1)).segment(any(), anyLong(), any());
        assertEquals(Status.DONE, repository.readState(hourDir()).orElseThrow().status());
    }

    @Test
    void fileRecordedAsSegmentedWithoutAPlanIsSegmentedAgain() throws Exception {
        Path in = Files.createDirectories(tmp.resolve("in"));
        Files.write(in.resolve("20040316000011.wav"), MP3);
        repository.writeState(hourDir(), FileState.pending("20040316000011.wav", "20040316000011.wav", Instant.now())
                .completed(Stage.SEGMENTED, Instant.now()));
        repository.writeTranscript(hourDir(), new Transcript("pt", List.of(new TranscriptPiece(0, 60, "Programa."))));
        when(segmentation.segment(any(), anyLong(), any()))
                .thenReturn(new SegmentPlan(List.of(new PlannedSegment(0, 3600, PROGRAM, true, true))));
        when(analysis.analyse(any(), any(), any(), any()))
                .thenReturn(new AnalysisReply("", "", List.of(), "", "MISC", "", List.of(), "", false, ""));

        RunResult result = runService.run(in, tmp.resolve("out"));

        assertEquals(List.of(), result.failed());
        verify(speechToText, never()).transcribe(any(), any());
        verify(segmentation, times(1)).segment(any(), anyLong(), any());
        assertEquals(Status.DONE, repository.readState(hourDir()).orElseThrow().status());
    }
}
