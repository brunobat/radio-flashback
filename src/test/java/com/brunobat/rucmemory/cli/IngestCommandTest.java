package com.brunobat.rucmemory.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;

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
        Files.write(input.resolve("notes.txt"), new byte[] { 1 });

        LaunchResult result = launcher.launch("ingest", "--input", tmp.resolve("in").toString(),
                "--output", tmp.resolve("out").toString());

        assertEquals(0, result.exitCode(), result.getErrorOutput());
        assertTrue(result.getOutput().contains("skipped (invalid name): 1"), result.getOutput());
        assertTrue(result.getOutput().contains("skipped: 2004/notes.txt (invalid name)"), result.getOutput());
    }

    @Test
    void unreadableInputRootExitsWithTwo(QuarkusMainLauncher launcher) throws IOException {
        Path input = Files.createDirectories(tmp.resolve("locked"));
        Files.setPosixFilePermissions(input, PosixFilePermissions.fromString("---------"));
        try {
            assumeFalse(Files.isReadable(input), "running with privileges that ignore permissions");

            LaunchResult result = launcher.launch("ingest", "--input", input.toString(),
                    "--output", tmp.resolve("out").toString());

            assertEquals(2, result.exitCode());
            assertTrue(result.getErrorOutput().contains("Input root is not readable"), result.getErrorOutput());
        } finally {
            Files.setPosixFilePermissions(input, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void skipCountsAreReportedPerReason(QuarkusMainLauncher launcher) throws IOException {
        Path input = Files.createDirectories(tmp.resolve("in"));
        Files.write(input.resolve("notes.txt"), new byte[] { 1 });
        Path locked = Files.createDirectories(input.resolve("locked"));
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("---------"));
        try {
            assumeFalse(Files.isReadable(locked), "running with privileges that ignore permissions");

            LaunchResult result = launcher.launch("ingest", "--input", input.toString(),
                    "--output", tmp.resolve("out").toString());

            assertEquals(0, result.exitCode(), result.getErrorOutput());
            assertTrue(result.getOutput().contains("skipped (invalid name): 1, skipped (other): 1"),
                    result.getOutput());
            assertTrue(result.getOutput().contains("skipped: locked (unreadable)"), result.getOutput());
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void failedFileExitsWithOne(QuarkusMainLauncher launcher) throws IOException {
        Path input = Files.createDirectories(tmp.resolve("in"));
        Files.writeString(input.resolve("20040316000011.wav"), "not audio");

        LaunchResult result = launcher.launch("ingest", "--input", input.toString(),
                "--output", tmp.resolve("out").toString());

        assertEquals(1, result.exitCode(), result.getErrorOutput());
        assertTrue(result.getOutput().contains("failed: 20040316000011.wav (unsupported or unreadable audio)"),
                result.getOutput());
    }

    @Test
    void runAlreadyHoldingTheOutputExitsWithTwo(QuarkusMainLauncher launcher) throws IOException {
        Path input = Files.createDirectories(tmp.resolve("in"));
        Path output = Files.createDirectories(tmp.resolve("out"));
        try (FileChannel channel = FileChannel.open(output.resolve(".lock"), StandardOpenOption.CREATE,
                StandardOpenOption.WRITE); FileLock held = channel.lock()) {

            LaunchResult result = launcher.launch("ingest", "--input", input.toString(), "--output", output.toString());

            assertEquals(2, result.exitCode());
            assertTrue(result.getErrorOutput().contains("Another run is in progress on " + output),
                    result.getErrorOutput());
        }
    }
}
