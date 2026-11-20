package com.brunobat.rucmemory.ingest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileDiscoveryTest {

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

        DiscoveryResult result = new FileDiscovery().discover(input);

        assertEquals(List.of("20040315230011.WAV", "20040316000011.wav", "20040316010011.wav"),
                result.broadcastFiles().stream().map(f -> f.name().fileName()).toList());
        assertEquals(Path.of("2003/20040316000011.wav"), result.broadcastFiles().get(1).relativePath());
    }

    @Test
    void sameTimeIsOrderedByRelativePath() throws IOException {
        touch("b/20040316000011.wav");
        touch("a/20040316000011.wav");

        DiscoveryResult result = new FileDiscovery().discover(input);

        assertEquals(List.of(Path.of("a/20040316000011.wav"), Path.of("b/20040316000011.wav")),
                result.broadcastFiles().stream().map(DiscoveredFile::relativePath).toList());
    }

    @Test
    void invalidNamesAreReportedAsSkipped() throws IOException {
        touch("notes.txt");
        touch("x/2004031600.wav");
        touch("20041340000000.wav");
        touch("20040316000011.wav");

        DiscoveryResult result = new FileDiscovery().discover(input);

        assertEquals(1, result.broadcastFiles().size());
        assertEquals(List.of(Path.of("20041340000000.wav"), Path.of("notes.txt"), Path.of("x/2004031600.wav")),
                result.skipped().stream().map(DiscoveryResult.Skipped::relativePath).toList());
        result.skipped().forEach(s -> assertEquals(DiscoveryResult.INVALID_NAME, s.reason()));
    }
}
