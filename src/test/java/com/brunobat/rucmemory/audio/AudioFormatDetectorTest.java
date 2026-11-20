package com.brunobat.rucmemory.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AudioFormatDetectorTest {

    @TempDir
    Path dir;

    private final AudioFormatDetector detector = new AudioFormatDetector();

    private Optional<AudioFormat> detect(byte[] content) throws IOException {
        Path file = Files.write(dir.resolve("20040316000011.wav"), content);
        return detector.detect(file);
    }

    @Test
    void id3TaggedFileNamedWavIsMp3() throws IOException {
        assertEquals(Optional.of(AudioFormat.MP3), detect("ID3\u0004\u0000\u0000\u0000\u0000\u0000\u0000".getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    void bareMpegFrameIsMp3() throws IOException {
        assertEquals(Optional.of(AudioFormat.MP3), detect(new byte[] { (byte) 0xFF, (byte) 0xFB, (byte) 0x90, 0x64 }));
    }

    @Test
    void riffWaveIsWav() throws IOException {
        assertEquals(Optional.of(AudioFormat.WAV), detect("RIFF$\u0000\u0000\u0000WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    void riffWithoutWaveIsUnsupported() throws IOException {
        assertEquals(Optional.empty(), detect("RIFF$\u0000\u0000\u0000AVI LIST".getBytes(StandardCharsets.ISO_8859_1)));
    }

    @Test
    void emptyFileIsUnsupported() throws IOException {
        assertEquals(Optional.empty(), detect(new byte[0]));
    }

    @Test
    void textFileIsUnsupported() throws IOException {
        assertEquals(Optional.empty(), detect("this is not audio".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void missingFileIsUnsupported() {
        assertEquals(Optional.empty(), detector.detect(dir.resolve("absent.wav")));
    }
}
