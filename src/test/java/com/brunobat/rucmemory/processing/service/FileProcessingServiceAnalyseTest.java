package com.brunobat.rucmemory.processing.service;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static com.brunobat.rucmemory.analysis.model.BlockType.STATION_BREAK;
import static org.junit.jupiter.api.Assertions.assertEquals;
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
import java.util.List;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentAnalysis;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;
import com.brunobat.rucmemory.catalog.model.ProgramType;
import com.brunobat.rucmemory.processing.model.FileState;
import com.brunobat.rucmemory.processing.model.Stage;
import com.brunobat.rucmemory.processing.model.Status;
import com.brunobat.rucmemory.processing.model.Step;
import com.brunobat.rucmemory.processing.repository.FileStateRepository;
import com.brunobat.rucmemory.run.model.RunResult;
import com.brunobat.rucmemory.run.service.RunService;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.service.SpeechToTextService;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class FileProcessingServiceAnalyseTest {

    private static final byte[] MP3 = { 'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0 };

    private static final SegmentPlan ONE_PROGRAM = new SegmentPlan(
            List.of(new PlannedSegment(0, 3600, PROGRAM, true, true)));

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

    private Path oneFile(Transcript transcript) throws IOException, Exception {
        Path in = Files.createDirectories(tmp.resolve("in"));
        Files.write(in.resolve("20040316000011.wav"), MP3);
        when(speechToText.transcribe(any(), any())).thenReturn(transcript);
        return in;
    }

    private Path dir() {
        return tmp.resolve("out/files/20040316000011");
    }

    private static AnalysisReply reply(String category, boolean discrepancy, String details) {
        return new AnalysisReply("Madrugada RUC", "Rita Alves", List.of("Pedro Gomes e Maria Reis"), "", category,
                "", List.of(), "", discrepancy, details);
    }

    @Test
    void hostTimeIsComparedWithTheFileNameTime() throws Exception {
        Path in = oneFile(new Transcript("pt", List.of(
                new TranscriptPiece(0, 20, "Boa noite, está a ouvir a Madrugada RUC."),
                new TranscriptPiece(300, 304, "São agora 2 da manhã."))));
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(ONE_PROGRAM);
        when(analysis.analyse(any(), any(), any(), any()))
                .thenReturn(reply("MISC", true, "O locutor diz 02:00; o ficheiro indica cerca das 00:05."));

        runService.run(in, tmp.resolve("out"));

        ArgumentCaptor<String> start = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> transcript = ArgumentCaptor.forClass(String.class);
        verify(analysis).analyse(eq("20040316000011.wav"), start.capture(), any(), transcript.capture());
        assertEquals("2004-03-16T00:00:11+00:00", start.getValue());
        assertTrue(transcript.getValue().contains("[00:05:11] São agora 2 da manhã."), transcript.getValue());

        SegmentAnalysis stored = repository.readAnalysis(dir()).orElseThrow().segments().get(0);
        assertTrue(stored.discrepancy());
        assertTrue(stored.discrepancyDetails().contains("02:00") && stored.discrepancyDetails().contains("00:05"));
        assertEquals(List.of("Pedro Gomes", "Maria Reis"), stored.guests());
        FileState state = repository.readState(dir()).orElseThrow();
        assertEquals(Stage.ANALYZED, state.stage());
        assertEquals(Status.DONE, state.status());
    }

    @Test
    void stationBreaksAreNotSentToTheModel() throws Exception {
        Path in = oneFile(new Transcript("pt", List.of(
                new TranscriptPiece(0, 25, "RUC, Rádio Universidade de Coimbra."),
                new TranscriptPiece(30, 590, "Notícias da meia-noite."),
                new TranscriptPiece(600, 3530, "Fora de Órbita."),
                new TranscriptPiece(3540, 3599, "Publicidade."))));
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(new SegmentPlan(List.of(
                new PlannedSegment(0, 30, STATION_BREAK, true, false),
                new PlannedSegment(30, 600, PROGRAM, false, false),
                new PlannedSegment(600, 3540, PROGRAM, false, false),
                new PlannedSegment(3540, 3599, STATION_BREAK, false, true))));
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(reply("NEWS", false, ""));

        runService.run(in, tmp.resolve("out"));

        verify(analysis, times(2)).analyse(any(), any(), any(), any());
        List<SegmentAnalysis> stored = repository.readAnalysis(dir()).orElseThrow().segments();
        assertEquals(4, stored.size());
        assertEquals(SegmentAnalysis.stationBreak(), stored.get(0));
        assertEquals(ProgramType.NEWS, stored.get(1).category());
        assertEquals(SegmentAnalysis.stationBreak(), stored.get(3));
    }

    @Test
    void unknownCategoryIsRetriedAndThenFailsTheFile() throws Exception {
        Path in = oneFile(new Transcript("pt", List.of(new TranscriptPiece(0, 20, "Conversa."))));
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(ONE_PROGRAM);
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(reply("TALK_SHOW", false, ""));

        RunResult result = runService.run(in, tmp.resolve("out"));

        verify(analysis, times(3)).analyse(any(), any(), any(), any());
        assertTrue(result.failed().get(0).reason().contains("unknown category 'TALK_SHOW'"));
        FileState state = repository.readState(dir()).orElseThrow();
        assertEquals(Status.FAILED, state.status());
        assertEquals(Step.ANALYSE, state.lastError().step());
        assertEquals(Stage.SEGMENTED, state.stage());
    }

    @Test
    void unknownCategoryFollowedByAValidOneSucceeds() throws Exception {
        Path in = oneFile(new Transcript("pt", List.of(new TranscriptPiece(0, 20, "Conversa."))));
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(ONE_PROGRAM);
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(reply("TALK_SHOW", false, ""))
                .thenReturn(reply("INTERVIEW", false, ""));

        RunResult result = runService.run(in, tmp.resolve("out"));

        assertEquals(List.of(), result.failed());
        assertEquals(ProgramType.INTERVIEW,
                repository.readAnalysis(dir()).orElseThrow().segments().get(0).category());
    }

    @Test
    void hourWithoutSpeechIsMusicOfNoParticularGenre() throws Exception {
        Path in = oneFile(new Transcript("pt", List.of()));

        RunResult result = runService.run(in, tmp.resolve("out"));

        assertEquals(List.of(), result.failed());
        verify(segmentation, never()).segment(any(), anyLong(), any());
        verify(analysis, never()).analyse(any(), any(), any(), any());
        SegmentAnalysis only = repository.readAnalysis(dir()).orElseThrow().segments().get(0);
        assertEquals(ProgramType.MUSIC, only.category());
        assertEquals("misc", only.musicGenre());
        assertEquals("", only.programName());
        assertEquals("", only.author());
        assertEquals(List.of(), only.guests());
        assertEquals(Status.DONE, repository.readState(dir()).orElseThrow().status());
    }
}
