package com.brunobat.rucmemory.e2e;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.junit.main.LaunchResult;
import io.quarkus.test.junit.main.QuarkusMainLauncher;
import io.quarkus.test.junit.main.QuarkusMainTest;

/**
 * Runs the batch command over the fixture tree in {@code src/test/resources/fixtures/tree}, with speech-to-text and
 * the agents replaced by fakes, and checks everything a user would look at afterwards.
 */
@QuarkusMainTest
@TestProfile(EndToEndProfile.class)
class IngestEndToEndTest {

    private static final byte[] BOM = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };

    @TempDir
    Path out;

    private static Path tree() throws URISyntaxException {
        return Path.of(IngestEndToEndTest.class.getResource("/fixtures/tree").toURI());
    }

    private List<String> csv(String name) throws IOException {
        byte[] bytes = Files.readAllBytes(out.resolve("csv").resolve(name));
        assertArrayEquals(BOM, Arrays.copyOf(bytes, 3), name + " starts with a BOM");
        return List.of(new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8).split("\r\n"));
    }

    private String state(String relativeDir) throws IOException {
        return Files.readString(out.resolve("files").resolve(relativeDir).resolve("state.json"));
    }

    @Test
    void ingestOfTheFixtureTree(QuarkusMainLauncher launcher) throws Exception {
        LaunchResult result = launcher.launch("ingest", "--input", tree().toString(), "--output", out.toString());

        // one corrupt file
        assertEquals(1, result.exitCode(), result.getErrorOutput());
        String output = result.getOutput();
        assertTrue(output.contains("processed: 3, already done: 0, skipped (invalid name): 2, skipped (other): 0, "
                + "failed: 1"), output);
        assertTrue(output.contains("skipped: 2004/03/17/2004031600.wav (invalid name)"), output);
        assertTrue(output.contains("skipped: notes.txt (invalid name)"), output);
        assertTrue(output.contains("failed: 2004/03/17/20040317010000.wav (unsupported or unreadable audio)"),
                output);
        assertTrue(output.contains("exported: 4 rows to " + out.resolve("csv")), output);

        // MP3 content in a .wav name and a real WAV both went all the way; the corrupt one stopped at TRANSCRIBE
        for (String done : List.of("2004/03/16/20040316230000", "2004/03/17/20040317000000")) {
            String state = state(done);
            assertTrue(state.contains("\"stage\" : \"ANALYZED\"") && state.contains("\"status\" : \"DONE\""), state);
        }
        assertTrue(state("2004/03/16/20040316230000").contains("\"detectedFormat\" : \"MP3\""));
        assertTrue(state("2004/03/17/20040317000000").contains("\"detectedFormat\" : \"WAV\""));
        String corrupt = state("2004/03/17/20040317010000");
        assertTrue(corrupt.contains("\"status\" : \"FAILED\"") && corrupt.contains("\"step\" : \"TRANSCRIBE\""),
                corrupt);

        List<String> programs = csv("programs.csv");
        assertEquals(List.of(
                "program_id;source_files;block_type;category;music_genre;program_name;author;sound_technician;"
                        + "start_time;end_time;summary;discrepancy;discrepancy_details",
                "20040316230000-01;20040316230000.wav;STATION_BREAK;MISC;;;;;2004-03-16T23:00:00+00:00;"
                        + "2004-03-16T23:01:00+00:00;;false;",
                "20040316230000-02;20040316230000.wav|20040317000000.wav;PROGRAM;MUSIC;rock;Rock em Stock;Ana Lopes;;"
                        + "2004-03-16T23:01:00+00:00;2004-03-17T00:30:00+00:00;;false;",
                "20040317000000-02;20040317000000.wav;STATION_BREAK;MISC;;;;;2004-03-17T00:30:00+00:00;"
                        + "2004-03-17T00:31:00+00:00;;false;",
                "20040317000000-03;20040317000000.wav;PROGRAM;NEWS;;Noticiário RUC;;;2004-03-17T00:31:00+00:00;"
                        + "2004-03-17T01:00:00+00:00;A greve na universidade continua. As eleições académicas são "
                        + "amanhã.;true;\"O locutor diz 02:00; o ficheiro indica 00:31.\""),
                programs);
        assertEquals(1, programs.stream().filter(l -> l.contains("20040316230000.wav|20040317000000.wav")).count());

        assertEquals(List.of("program_id;guest", "20040316230000-02;Pedro Gomes", "20040316230000-02;Maria Reis",
                "20040316230000-02;Rui Costa"), csv("guests.csv"));
        assertEquals(List.of("program_id;position;headline", "20040317000000-03;1;Greve na universidade",
                "20040317000000-03;2;Eleições académicas"), csv("headlines.csv"));
        Set<String> ids = programs.stream().skip(1).map(l -> l.split(";", 2)[0]).collect(Collectors.toSet());
        for (String child : List.of(csv("guests.csv"), csv("headlines.csv")).stream()
                .flatMap(l -> l.stream().skip(1)).toList()) {
            assertTrue(ids.contains(child.split(";", 2)[0]), child);
        }
    }

    @Test
    void secondIngestRedoesNothingAndExportsTheSameBytes(QuarkusMainLauncher launcher) throws Exception {
        launcher.launch("ingest", "--input", tree().toString(), "--output", out.toString());
        byte[] programs = Files.readAllBytes(out.resolve("csv/programs.csv"));

        LaunchResult again = launcher.launch("ingest", "--input", tree().toString(), "--output", out.toString());

        // the failed file is retried and fails again; the two finished ones are left alone
        assertEquals(1, again.exitCode());
        assertTrue(again.getOutput().contains("processed: 1, already done: 2"), again.getOutput());
        assertArrayEquals(programs, Files.readAllBytes(out.resolve("csv/programs.csv")));
    }
}
