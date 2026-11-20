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
import java.util.ArrayList;
import java.util.List;

import jakarta.inject.Inject;

import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;
import com.brunobat.rucmemory.analysis.service.SegmentPlanValidator;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;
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
class FileProcessingServiceSegmentTest {

    /** Smallest context window, in tokens, documented as enough for one hour of speech with time codes. */
    private static final int MIN_CONTEXT_TOKENS = 32768;

    private static final byte[] MP3 = { 'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0 };

    private static final Transcript HOUR = new Transcript("pt", List.of(
            new TranscriptPiece(0, 25, "Rádio Universidade de Coimbra, RUC."),
            new TranscriptPiece(30, 590, "Noticiário. Boa noite, as notícias da meia-noite."),
            new TranscriptPiece(600, 3530, "Começa agora o Fora de Órbita, com João Silva."),
            new TranscriptPiece(3540, 3599, "Publicidade. RUC, a rádio da universidade.")));

    private static final SegmentPlan FOUR_BLOCKS = new SegmentPlan(List.of(
            new PlannedSegment(0, 30, STATION_BREAK, true, false),
            new PlannedSegment(30, 600, PROGRAM, false, false),
            new PlannedSegment(600, 3540, PROGRAM, false, false),
            new PlannedSegment(3540, 3599, STATION_BREAK, false, true)));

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
    void analysisSucceeds() {
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(new AnalysisReply("", "", List.of(), "",
                "MUSIC", "", List.of(), "", false, ""));
    }

    private Path oneFile() throws IOException {
        Path in = Files.createDirectories(tmp.resolve("in"));
        Files.write(in.resolve("20040316000011.wav"), MP3);
        return in;
    }

    private Path dir() {
        return tmp.resolve("out/files/20040316000011");
    }

    @Test
    void fourBlockPlanIsPersistedBeforeTheStageCompletes() throws Exception {
        Path in = oneFile();
        when(speechToText.transcribe(any(), any())).thenReturn(HOUR);
        when(segmentation.segment(eq("20040316000011.wav"), eq(3599L), any())).thenReturn(FOUR_BLOCKS);

        runService.run(in, tmp.resolve("out"));

        List<PlannedSegment> saved = repository.readSegments(dir()).orElseThrow().segments();
        assertEquals(List.of(STATION_BREAK, PROGRAM, PROGRAM, STATION_BREAK),
                saved.stream().map(PlannedSegment::blockType).toList());
        assertEquals(List.of(0.0, 30.0, 600.0, 3540.0), saved.stream().map(PlannedSegment::startSecond).toList());
        assertTrue(repository.readState(dir()).orElseThrow().stage().compareTo(Stage.SEGMENTED) >= 0);
    }

    @Test
    void overlappingPlanIsRetriedAndThenFailsTheFile() throws Exception {
        Path in = oneFile();
        when(speechToText.transcribe(any(), any())).thenReturn(HOUR);
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(new SegmentPlan(List.of(
                new PlannedSegment(0, 900, PROGRAM, true, false),
                new PlannedSegment(600, 3599, PROGRAM, false, true))));

        RunResult result = runService.run(in, tmp.resolve("out"));

        // one attempt plus the two retries configured by default
        verify(segmentation, times(3)).segment(any(), anyLong(), any());
        assertEquals(1, result.failed().size());
        assertTrue(result.failed().get(0).reason().contains("segments overlap"), result.failed().get(0).reason());
        FileState state = repository.readState(dir()).orElseThrow();
        assertEquals(Status.FAILED, state.status());
        assertEquals(Step.SEGMENT, state.lastError().step());
        assertEquals(Stage.TRANSCRIBED, state.stage());
        assertTrue(repository.readSegments(dir()).isEmpty());
    }

    @Test
    void transcriptWithoutSpeechIsNotSentToTheModel() throws Exception {
        Path in = oneFile();
        when(speechToText.transcribe(any(), any())).thenReturn(new Transcript("pt", List.of()));

        runService.run(in, tmp.resolve("out"));

        verify(segmentation, never()).segment(any(), anyLong(), any());
        assertEquals(SegmentPlanValidator.withoutSpeech(), repository.readSegments(dir()).orElseThrow());
    }

    @Test
    void fullHourReachesTheModelUntruncatedWithEnoughContext() throws Exception {
        Path in = oneFile();
        List<TranscriptPiece> pieces = new ArrayList<>();
        for (int s = 0; s < 3600; s += 5) {
            pieces.add(new TranscriptPiece(s, s + 5, "Frase número " + s + " dita na rádio universitária."));
        }
        when(speechToText.transcribe(any(), any())).thenReturn(new Transcript("pt", pieces));
        when(segmentation.segment(any(), anyLong(), any())).thenReturn(SegmentPlanValidator.withoutSpeech());

        runService.run(in, tmp.resolve("out"));

        ArgumentCaptor<String> transcript = ArgumentCaptor.forClass(String.class);
        verify(segmentation).segment(any(), eq(3600L), transcript.capture());
        assertEquals(720, transcript.getValue().lines().count());
        assertTrue(transcript.getValue().endsWith("[3595.0-3600.0] Frase número 3595 dita na rádio universitária."));
        int context = ConfigProvider.getConfig()
                .getValue("quarkus.langchain4j.ollama.chat-model.model-options.num-ctx", Integer.class);
        assertTrue(context >= MIN_CONTEXT_TOKENS, "num-ctx " + context);
    }
}
