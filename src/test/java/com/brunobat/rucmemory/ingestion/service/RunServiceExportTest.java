package com.brunobat.rucmemory.ingestion.service;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import jakarta.inject.Inject;

import org.junit.jupiter.api.BeforeEach;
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
import com.brunobat.rucmemory.ingestion.repository.FileStateRepository;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.service.SpeechToTextService;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class RunServiceExportTest {

    private static final byte[] MP3 = { 'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0 };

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
    void modelsAnswer() throws Exception {
        when(speechToText.transcribe(any(), any()))
                .thenReturn(new Transcript("pt", List.of(new TranscriptPiece(0, 30, "Rock em Stock, com Ana Lopes."))));
        when(segmentation.segment(any(), anyLong(), any()))
                .thenReturn(new SegmentPlan(List.of(new PlannedSegment(0, 3600, PROGRAM, true, true))));
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(new AnalysisReply("Rock em Stock", "Ana Lopes",
                List.of("Pedro Gomes"), "", "MUSIC", "rock", List.of(), "", false, ""));
    }

    private static List<String> csvLines(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).substring(1).lines().toList();
    }

    @Test
    void successfulRunLeavesTheWholeOutputTreeAndTheCsvs() throws IOException {
        Path in = Files.createDirectories(tmp.resolve("in/2004"));
        Files.write(in.resolve("20040316230000.wav"), MP3);
        Files.write(in.resolve("20040317000000.wav"), MP3);
        Path out = tmp.resolve("out");

        RunResult result = runService.run(tmp.resolve("in"), out);

        for (String base : List.of("20040316230000", "20040317000000")) {
            Path dir = out.resolve("files/2004").resolve(base);
            for (String json : List.of("state.json", "transcript.json", "segments.json", "analysis.json")) {
                assertTrue(Files.isRegularFile(dir.resolve(json)), dir.resolve(json).toString());
            }
            FileState state = repository.readState(dir).orElseThrow();
            assertEquals(Stage.ANALYZED, state.stage());
            assertEquals(Status.DONE, state.status());
        }
        // consecutive hours of the same program become one row
        assertEquals(1, result.exportedRows());
        assertEquals(out.resolve("csv"), result.csvDir());
        List<String> programs = csvLines(out.resolve("csv/programs.csv"));
        assertEquals(2, programs.size());
        assertTrue(programs.get(1).startsWith("20040316230000-01;20040316230000.wav|20040317000000.wav;"),
                programs.get(1));
        assertEquals(List.of("program_id;guest", "20040316230000-01;Pedro Gomes"),
                csvLines(out.resolve("csv/guests.csv")));
        assertEquals(List.of("program_id;position;headline"), csvLines(out.resolve("csv/headlines.csv")));
    }

    @Test
    void failedFileContributesNothingButTheOthersAreStillExported() throws IOException {
        Path in = Files.createDirectories(tmp.resolve("in"));
        Files.writeString(in.resolve("20040316230000.wav"), "not audio");
        Files.write(in.resolve("20040317030000.wav"), MP3);
        Path out = tmp.resolve("out");

        RunResult result = runService.run(in, out);

        assertEquals(1, result.failed().size());
        List<String> programs = csvLines(out.resolve("csv/programs.csv"));
        assertEquals(2, programs.size());
        assertTrue(programs.get(1).startsWith("20040317030000-01;20040317030000.wav;"), programs.get(1));
    }
}
