package com.brunobat.rucmemory.broadcast.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.broadcast.model.DiscoveredFile;
import com.brunobat.rucmemory.broadcast.model.DiscoveryResult;

class FileDiscoveryServiceTest {

    @TempDir
    Path input;

    private void touch(String relative) throws IOException {
        Path file = input.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[] { 1 });
    }

    @Test
    void ordersByFileNameTimeAcrossFolders() throws IOException {
        touch("2004/03/20040316010011.wav");
        touch("2003/20040316000011.wav");
        touch("a/b/c/20040315230011.WAV");

        DiscoveryResult result = new FileDiscoveryService().discover(input);

        assertEquals(List.of("20040315230011.WAV", "20040316000011.wav", "20040316010011.wav"),
                result.broadcastFiles().stream().map(f -> f.name().fileName()).toList());
        assertEquals(Path.of("2003/20040316000011.wav"), result.broadcastFiles().get(1).relativePath());
    }

    @Test
    void sameTimeIsOrderedByRelativePath() throws IOException {
        touch("b/20040316000011.wav");
        touch("a/20040316000011.wav");

        DiscoveryResult result = new FileDiscoveryService().discover(input);

        assertEquals(List.of(Path.of("a/20040316000011.wav"), Path.of("b/20040316000011.wav")),
                result.broadcastFiles().stream().map(DiscoveredFile::relativePath).toList());
    }

    @Test
    void invalidNamesAreReportedAsSkipped() throws IOException {
        touch("notes.txt");
        touch("x/2004031600.wav");
        touch("20041340000000.wav");
        touch("20040316000011.wav");

        DiscoveryResult result = new FileDiscoveryService().discover(input);

        assertEquals(1, result.broadcastFiles().size());
        assertEquals(List.of(Path.of("20041340000000.wav"), Path.of("notes.txt"), Path.of("x/2004031600.wav")),
                result.skipped().stream().map(DiscoveryResult.Skipped::relativePath).toList());
        result.skipped().forEach(s -> assertEquals(DiscoveryResult.INVALID_NAME, s.reason()));
    }

    @Test
    void symlinkedRootIsWalked() throws IOException {
        touch("tree/2004/20040316000011.wav");
        Path link = Files.createSymbolicLink(input.resolve("root-link"), input.resolve("tree"));

        DiscoveryResult result = new FileDiscoveryService().discover(link);

        assertEquals(List.of(Path.of("2004/20040316000011.wav")),
                result.broadcastFiles().stream().map(DiscoveredFile::relativePath).toList());
    }

    @Test
    void symlinkedFoldersAreFollowedAndOrderedWithTheRest(@TempDir Path elsewhere) throws IOException {
        touch("2004/20040316010011.wav");
        Files.createDirectories(elsewhere.resolve("2003"));
        Files.write(elsewhere.resolve("2003/20040316000011.wav"), new byte[] { 1 });
        Files.createSymbolicLink(input.resolve("2003"), elsewhere.resolve("2003"));

        DiscoveryResult result = new FileDiscoveryService().discover(input);

        assertEquals(List.of(Path.of("2003/20040316000011.wav"), Path.of("2004/20040316010011.wav")),
                result.broadcastFiles().stream().map(DiscoveredFile::relativePath).toList());
    }

    @Test
    void linkLoopIsReportedOnceAndWalkCompletes() throws IOException {
        touch("a/20040316000011.wav");
        Files.createSymbolicLink(input.resolve("a/back"), input);

        DiscoveryResult result = new FileDiscoveryService().discover(input);

        assertEquals(1, result.broadcastFiles().size());
        assertEquals(List.of(new DiscoveryResult.Skipped(Path.of("a/back"), FileDiscoveryService.LINK_LOOP)),
                result.skipped());
    }

    @Test
    void unreadableFolderIsReportedAndSiblingsAreStillFound() throws IOException {
        touch("2004/20040316000011.wav");
        touch("locked/20040316010011.wav");
        Path locked = input.resolve("locked");
        Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("---------"));
        try {
            assumeFalse(Files.isReadable(locked), "running with privileges that ignore permissions");

            DiscoveryResult result = new FileDiscoveryService().discover(input);

            assertEquals(List.of(Path.of("2004/20040316000011.wav")),
                    result.broadcastFiles().stream().map(DiscoveredFile::relativePath).toList());
            assertEquals(List.of(new DiscoveryResult.Skipped(Path.of("locked"), FileDiscoveryService.UNREADABLE)),
                    result.skipped());
        } finally {
            Files.setPosixFilePermissions(locked, PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void folderReachedThroughTwoPathsIsKeptOnce() throws IOException {
        touch("2004/20040316000011.wav");
        Files.createSymbolicLink(input.resolve("latest"), input.resolve("2004"));

        DiscoveryResult result = new FileDiscoveryService().discover(input);

        assertEquals(List.of(Path.of("2004/20040316000011.wav")),
                result.broadcastFiles().stream().map(DiscoveredFile::relativePath).toList());
        assertEquals(List.of(new DiscoveryResult.Skipped(Path.of("latest/20040316000011.wav"),
                FileDiscoveryService.DUPLICATE_OF + "2004/20040316000011.wav")), result.skipped());
    }

    @Test
    void linkedFileInsideTheTreeIsKeptOnce() throws IOException {
        touch("a/20040316000011.wav");
        Files.createDirectories(input.resolve("b"));
        Files.createSymbolicLink(input.resolve("b/20040316000011.wav"), input.resolve("a/20040316000011.wav"));

        DiscoveryResult result = new FileDiscoveryService().discover(input);

        assertEquals(List.of(Path.of("a/20040316000011.wav")),
                result.broadcastFiles().stream().map(DiscoveredFile::relativePath).toList());
        assertEquals(List.of(new DiscoveryResult.Skipped(Path.of("b/20040316000011.wav"),
                FileDiscoveryService.DUPLICATE_OF + "a/20040316000011.wav")), result.skipped());
    }

    @Test
    void excludedOutputFolderInsideTheInputIsNotWalked() throws IOException {
        touch("2004/20040316000011.wav");
        touch("ruc-output/files/2004/20040316000011/state.json");

        DiscoveryResult result = new FileDiscoveryService().discover(input, input.resolve("ruc-output"));

        assertEquals(1, result.broadcastFiles().size());
        assertEquals(List.of(), result.skipped());
    }
}
