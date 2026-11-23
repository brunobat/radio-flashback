package com.brunobat.rucmemory.catalog.service;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static com.brunobat.rucmemory.analysis.model.BlockType.STATION_BREAK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.brunobat.rucmemory.analysis.model.BlockType;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentAnalysis;
import com.brunobat.rucmemory.catalog.model.FilePrograms;
import com.brunobat.rucmemory.catalog.model.ProgramRecord;
import com.brunobat.rucmemory.catalog.model.ProgramType;
import com.brunobat.rucmemory.ingestion.model.BroadcastFileName;

class ProgramMergeServiceTest {

    private final ProgramMergeService merger = new ProgramMergeService(Duration.ofMinutes(5));

    private static SegmentAnalysis program(String name, String author, List<String> guests, List<String> headlines,
            boolean discrepancy, String details) {
        return new SegmentAnalysis(name, author, guests, "", ProgramType.MUSIC, "rock", headlines, "", discrepancy,
                details);
    }

    private static SegmentAnalysis named(String name) {
        return program(name, "Ana Lopes", List.of(), List.of(), false, "");
    }

    /** A file whose segments split the hour evenly; each entry is a block type with its analysis. */
    private static FilePrograms file(String fileName, Object... typesAndAnalyses) {
        BroadcastFileName name = BroadcastFileName.parse(fileName).orElseThrow();
        int n = typesAndAnalyses.length / 2;
        double length = 3600.0 / n;
        List<ProgramRecord> records = IntStream.range(0, n).mapToObj(i -> ProgramAssemblyService.record(name, i,
                new PlannedSegment(i * length, (i + 1) * length, (BlockType) typesAndAnalyses[2 * i], i == 0,
                        i == n - 1),
                (SegmentAnalysis) typesAndAnalyses[2 * i + 1])).toList();
        return new FilePrograms(name, records, true, true);
    }

    @Test
    void programAcrossMidnightIsOneRowListingBothFiles() {
        List<ProgramRecord> rows = merger.merge(List.of(
                file("20040316230000.wav", STATION_BREAK, SegmentAnalysis.stationBreak(), PROGRAM,
                        named("Rock em Stock")),
                file("20040317000000.wav", PROGRAM, named("Rock em Stock"), STATION_BREAK,
                        SegmentAnalysis.stationBreak())));

        assertEquals(3, rows.size());
        ProgramRecord merged = rows.get(1);
        assertEquals("20040316230000-02", merged.programId());
        assertEquals(List.of("20040316230000.wav", "20040317000000.wav"), merged.sourceFiles());
        assertEquals("2004-03-16T23:30:00Z", merged.start().toInstant().toString());
        assertEquals("2004-03-17T00:30:00Z", merged.end().toInstant().toString());
        assertEquals("20040317000000-02", rows.get(2).programId());
    }

    @Test
    void missingHourBetweenFilesKeepsTwoRows() {
        List<ProgramRecord> rows = merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, named("Rock em Stock")),
                file("20040317010000.wav", PROGRAM, named("Rock em Stock"))));

        assertEquals(2, rows.size());
    }

    @Test
    void startWithinTheToleranceStillCountsAsConsecutive() {
        assertEquals(1, merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, named("Rock em Stock")),
                file("20040317000400.wav", PROGRAM, named("Rock em Stock")))).size());
        assertEquals(2, merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, named("Rock em Stock")),
                file("20040317000600.wav", PROGRAM, named("Rock em Stock")))).size());
    }

    @Test
    void differentNamesKeepTwoRows() {
        assertEquals(2, merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, named("Rock em Stock")),
                file("20040317000000.wav", PROGRAM, named("Jazz a Dois")))).size());
    }

    @Test
    void namesAreComparedWithoutCaseOrAccents() {
        assertEquals(1, merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, named("Fora de Órbita")),
                file("20040317000000.wav", PROGRAM, named("  fora de  orbita ")))).size());
    }

    @Test
    void unnamedPartsNeedTheSameAuthorAndCategory() {
        assertEquals(1, merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, named("")),
                file("20040317000000.wav", PROGRAM, named("")))).size());
        assertEquals(2, merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, named("")),
                file("20040317000000.wav", PROGRAM, program("", "Rui Costa", List.of(), List.of(), false, ""))))
                .size());
        assertEquals(2, merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, named("Rock em Stock")),
                file("20040317000000.wav", PROGRAM, named("")))).size());
    }

    @Test
    void stationBreaksAtTheBoundaryAreNeverMerged() {
        assertEquals(2, merger.merge(List.of(
                file("20040316230000.wav", STATION_BREAK, SegmentAnalysis.stationBreak()),
                file("20040317000000.wav", STATION_BREAK, SegmentAnalysis.stationBreak()))).size());
    }

    @Test
    void segmentNotReachingTheBoundaryIsNotMerged() {
        FilePrograms first = file("20040316230000.wav", PROGRAM, named("Rock em Stock"));
        FilePrograms cut = new FilePrograms(first.name(), first.records(), true, false);

        assertEquals(2, merger.merge(List.of(cut, file("20040317000000.wav", PROGRAM, named("Rock em Stock"))))
                .size());
    }

    @Test
    void mergesChainAcrossThreeFiles() {
        List<ProgramRecord> rows = merger.merge(List.of(
                file("20040316220000.wav", PROGRAM, named("Noite Longa")),
                file("20040316230000.wav", PROGRAM, named("Noite Longa")),
                file("20040317000000.wav", PROGRAM, named("Noite Longa"), STATION_BREAK,
                        SegmentAnalysis.stationBreak())));

        assertEquals(2, rows.size());
        assertEquals(List.of("20040316220000.wav", "20040316230000.wav", "20040317000000.wav"),
                rows.get(0).sourceFiles());
        assertEquals("2004-03-16T22:00:00Z", rows.get(0).start().toInstant().toString());
        assertEquals("2004-03-17T00:30:00Z", rows.get(0).end().toInstant().toString());
    }

    @Test
    void mergedFieldsCombinePartsInTimeOrder() {
        List<String> sixHeadlines = List.of("h1", "h2", "h3", "h4", "h5", "h6");
        List<String> moreHeadlines = List.of("h5", "h6", "h7", "h8", "h9", "h10", "h11");
        SegmentAnalysis a = new SegmentAnalysis("Conversas", "", List.of("Pedro Gomes", "Maria Reis"), "",
                ProgramType.INTERVIEW, "", sixHeadlines, "", false, "");
        SegmentAnalysis b = new SegmentAnalysis("Conversas", "Rita Alves", List.of("Maria Reis", "Rui Costa"), "Zé",
                ProgramType.INTERVIEW, "", moreHeadlines, "Resumo da segunda parte.", true, "Diz 02:00.");

        ProgramRecord merged = merger.merge(List.of(file("20040316230000.wav", PROGRAM, a),
                file("20040317000000.wav", PROGRAM, b))).get(0);

        assertEquals(List.of("Pedro Gomes", "Maria Reis", "Rui Costa"), merged.guests());
        assertEquals(List.of("h1", "h2", "h3", "h4", "h5", "h6", "h7", "h8", "h9", "h10"), merged.headlines());
        assertEquals("Rita Alves", merged.author());
        assertEquals("Zé", merged.soundTechnician());
        assertEquals("Resumo da segunda parte.", merged.summary());
        assertTrue(merged.discrepancy());
        assertEquals("Diz 02:00.", merged.discrepancyDetails());
    }

    @Test
    void discrepancyDetailsOfSeveralPartsAreJoined() {
        ProgramRecord merged = merger.merge(List.of(
                file("20040316230000.wav", PROGRAM, program("X", "", List.of(), List.of(), true, "Diz terça.")),
                file("20040317000000.wav", PROGRAM, program("X", "", List.of(), List.of(), true, "Diz 02:00."))))
                .get(0);

        assertEquals("Diz terça. / Diz 02:00.", merged.discrepancyDetails());
    }
}
