package com.brunobat.rucmemory.catalog.service;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static com.brunobat.rucmemory.analysis.model.BlockType.STATION_BREAK;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.analysis.model.FileAnalysis;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentAnalysis;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.catalog.model.ProgramType;
import com.brunobat.rucmemory.processing.model.FileState;
import com.brunobat.rucmemory.processing.model.OutputLayout;
import com.brunobat.rucmemory.processing.model.Stage;
import com.brunobat.rucmemory.processing.repository.FileStateRepository;

import tools.jackson.databind.json.JsonMapper;

class CsvExportServiceTest {

    @TempDir
    Path out;

    private final FileStateRepository repository = new FileStateRepository(JsonMapper.builder().build());
    private final CsvExportService export = new CsvExportService(new ProgramAssemblyService(repository),
            new ProgramMergeService(Duration.ofMinutes(5)));

    private OutputLayout layout() {
        return new OutputLayout(out);
    }

    private void analysed(String relativeDir, String fileName, Stage stage, SegmentPlan plan, FileAnalysis analysis) {
        Path dir = layout().filesDir().resolve(relativeDir);
        repository.writeState(dir, FileState.pending(relativeDir + ".wav", fileName, Instant.EPOCH)
                .completed(stage, Instant.EPOCH));
        repository.writeSegments(dir, plan);
        repository.writeAnalysis(dir, analysis);
    }

    @BeforeEach
    void twoAnalysedHoursAndOneUnfinished() {
        SegmentAnalysis rock = new SegmentAnalysis("Rock em Stock", "Ana Lopes",
                List.of("Pedro Gomes", "Maria Reis", "Rui Costa"), "", ProgramType.MUSIC, "rock", List.of(), "",
                false, "");
        SegmentAnalysis news = new SegmentAnalysis("Noticiário RUC", "João Silva", List.of(), "Rui Costa",
                ProgramType.NEWS, "", List.of("Greve na universidade", "Eleições académicas"),
                "A greve continua; os alunos dizem \"basta\".\nHá eleições.", true,
                "Locutor diz 'terça, dia 17'; ficheiro indica 2004-03-16");
        analysed("2004/03/20040316230000", "20040316230000.wav", Stage.ANALYZED, new SegmentPlan(List.of(
                new PlannedSegment(0, 51, STATION_BREAK, true, false),
                new PlannedSegment(51, 3600, PROGRAM, false, true))),
                new FileAnalysis(List.of(SegmentAnalysis.stationBreak(), rock)));
        analysed("2004/03/20040317000000", "20040317000000.wav", Stage.ANALYZED, new SegmentPlan(List.of(
                new PlannedSegment(0, 1800, PROGRAM, true, false),
                new PlannedSegment(1800, 3600, PROGRAM, false, true))),
                new FileAnalysis(List.of(rock, news)));
        analysed("2004/03/20040317010000", "20040317010000.wav", Stage.SEGMENTED, new SegmentPlan(List.of(
                new PlannedSegment(0, 3600, PROGRAM, true, true))), new FileAnalysis(List.of()));
    }

    private List<String> lines(String name) throws IOException {
        byte[] bytes = Files.readAllBytes(layout().csvDir().resolve(name));
        assertArrayEquals(CsvWriter.BOM, Arrays.copyOf(bytes, 3), name + " starts with a BOM");
        return List.of(new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8).split("\r\n"));
    }

    @Test
    void programsAreExportedInTimeOrderWithMergedRowsAndStationBreaks() throws IOException {
        int rows = export.export(layout());

        List<String> programs = lines(CsvExportService.PROGRAMS);
        assertEquals(3, rows);
        assertEquals("program_id;source_files;block_type;category;music_genre;program_name;author;sound_technician;"
                + "start_time;end_time;summary;discrepancy;discrepancy_details", programs.get(0));
        assertEquals("20040316230000-01;20040316230000.wav;STATION_BREAK;MISC;;;;;2004-03-16T23:00:00+00:00;"
                + "2004-03-16T23:00:51+00:00;;false;", programs.get(1));
        assertEquals("20040316230000-02;20040316230000.wav|20040317000000.wav;PROGRAM;MUSIC;rock;Rock em Stock;"
                + "Ana Lopes;;2004-03-16T23:00:51+00:00;2004-03-17T00:30:00+00:00;;false;", programs.get(2));
        assertTrue(programs.get(3).startsWith("20040317000000-02;20040317000000.wav;PROGRAM;NEWS;;Noticiário RUC;"),
                programs.get(3));
        // the summary holds ; " and a line break, so it is quoted; the line split above only cuts at CRLF
        assertTrue(programs.get(3).contains(";\"A greve continua; os alunos dizem \"\"basta\"\".\nHá eleições.\";"),
                programs.get(3));
        assertTrue(programs.get(3).endsWith(";true;\"Locutor diz 'terça, dia 17'; ficheiro indica 2004-03-16\""),
                programs.get(3));
        assertEquals(4, programs.size());
    }

    @Test
    void childRowsPointAtExportedProgramsWithOneRowPerGuestAndHeadline() throws IOException {
        export.export(layout());

        Set<String> ids = lines(CsvExportService.PROGRAMS).stream().skip(1).map(l -> l.split(";", 2)[0])
                .collect(Collectors.toSet());
        List<String> guests = lines(CsvExportService.GUESTS);
        List<String> headlines = lines(CsvExportService.HEADLINES);
        assertEquals(List.of("program_id;guest", "20040316230000-02;Pedro Gomes", "20040316230000-02;Maria Reis",
                "20040316230000-02;Rui Costa"), guests);
        assertEquals(List.of("program_id;position;headline", "20040317000000-02;1;Greve na universidade",
                "20040317000000-02;2;Eleições académicas"), headlines);
        for (String line : List.of(guests, headlines).stream().flatMap(l -> l.stream().skip(1)).toList()) {
            assertTrue(ids.contains(line.split(";", 2)[0]), line);
        }
        assertTrue(guests.stream().noneMatch(l -> l.startsWith("20040317000000-02;")), "news has no guests");
    }

    @Test
    void exportingAgainGivesTheSameBytes() throws IOException {
        export.export(layout());
        byte[][] first = read();

        export.export(layout());

        assertArrayEquals(first[0], read()[0]);
        assertArrayEquals(first[1], read()[1]);
        assertArrayEquals(first[2], read()[2]);
    }

    @Test
    void outputWithoutAnalysedFilesGivesHeaderOnlyFiles() throws IOException {
        Path empty = Files.createDirectories(out.resolve("other"));
        new CsvExportService(new ProgramAssemblyService(repository), new ProgramMergeService(Duration.ofMinutes(5)))
                .export(new OutputLayout(empty));

        assertEquals(List.of("program_id;guest"),
                List.of(new String(Files.readAllBytes(empty.resolve("csv/guests.csv")), StandardCharsets.UTF_8)
                        .substring(1).split("\r\n")));
    }

    private byte[][] read() throws IOException {
        Path dir = layout().csvDir();
        return new byte[][] { Files.readAllBytes(dir.resolve(CsvExportService.PROGRAMS)),
                Files.readAllBytes(dir.resolve(CsvExportService.GUESTS)),
                Files.readAllBytes(dir.resolve(CsvExportService.HEADLINES)) };
    }
}
