package com.brunobat.rucmemory.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.quarkus.test.junit.main.LaunchResult;
import io.quarkus.test.junit.main.QuarkusMainLauncher;
import io.quarkus.test.junit.main.QuarkusMainTest;

@QuarkusMainTest
class IngestCommandTest {

    @TempDir
    Path tmp;

    @Test
    void missingInputRootExitsWithTwo(QuarkusMainLauncher launcher) {
        LaunchResult result = launcher.launch("ingest", "--input", tmp.resolve("absent").toString(),
                "--output", tmp.resolve("out").toString());
        assertEquals(2, result.exitCode());
        assertTrue(result.getErrorOutput().contains("Input root is not a directory"), result.getErrorOutput());
    }

    @Test
    void noInputConfiguredExitsWithTwo(QuarkusMainLauncher launcher) {
        LaunchResult result = launcher.launch("ingest", "--output", tmp.resolve("out").toString());
        assertEquals(2, result.exitCode());
        assertTrue(result.getErrorOutput().contains("No input root"), result.getErrorOutput());
    }

    @Test
    void unknownOptionExitsWithTwo(QuarkusMainLauncher launcher) {
        assertEquals(2, launcher.launch("ingest", "--bogus").exitCode());
    }

    @Test
    void validTreeReportsSkippedNames(QuarkusMainLauncher launcher) throws IOException {
        Path input = Files.createDirectories(tmp.resolve("in/2004"));
        Files.write(input.resolve("20040316000011.wav"), new byte[] { 1 });
        Files.write(input.resolve("notes.txt"), new byte[] { 1 });

        LaunchResult result = launcher.launch("ingest", "--input", tmp.resolve("in").toString(),
                "--output", tmp.resolve("out").toString());

        assertEquals(0, result.exitCode(), result.getErrorOutput());
        assertTrue(result.getOutput().contains("skipped (invalid name): 1"), result.getOutput());
        assertTrue(result.getOutput().contains("skipped: 2004/notes.txt (invalid name)"), result.getOutput());
    }
}
