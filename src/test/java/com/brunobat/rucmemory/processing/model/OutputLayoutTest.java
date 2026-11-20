package com.brunobat.rucmemory.processing.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import com.brunobat.rucmemory.broadcast.model.BroadcastFileName;
import com.brunobat.rucmemory.broadcast.model.DiscoveredFile;

class OutputLayoutTest {

    private static DiscoveredFile file(String relative) {
        Path path = Path.of(relative);
        return new DiscoveredFile(Path.of("/in").resolve(path), path,
                BroadcastFileName.parse(path.getFileName().toString()).orElseThrow());
    }

    @Test
    void perFileFolderMirrorsTheInputTree() {
        OutputLayout layout = new OutputLayout(Path.of("/out"));

        assertEquals(Path.of("/out/files/2004/03/20040316000011"),
                layout.fileDir(file("2004/03/20040316000011.wav")));
        assertEquals(Path.of("/out/files/20040316000011"), layout.fileDir(file("20040316000011.WAV")));
        assertEquals(Path.of("/out/csv"), layout.csvDir());
        assertEquals(Path.of("/out/.lock"), layout.lockFile());
    }
}
