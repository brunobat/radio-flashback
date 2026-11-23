package com.brunobat.rucmemory.ingestion.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;

import com.brunobat.rucmemory.ingestion.model.AudioFormat;

/**
 * Tells WAV from MP3 by looking at the bytes of a file, because broadcast files named {@code .wav} often hold MP3
 * data.
 */
@ApplicationScoped
public class AudioFormatDetectionService {

    private static final int HEADER_LENGTH = 12;

    /**
     * @return the format, or empty when the content is neither WAV nor MP3, or cannot be read
     */
    public Optional<AudioFormat> detect(Path file) {
        byte[] header;
        try (InputStream in = Files.newInputStream(file)) {
            header = in.readNBytes(HEADER_LENGTH);
        } catch (IOException e) {
            return Optional.empty();
        }
        if (isWave(header)) {
            return Optional.of(AudioFormat.WAV);
        }
        if (hasId3Tag(header) || hasMpegFrameSync(header)) {
            return Optional.of(AudioFormat.MP3);
        }
        return Optional.empty();
    }

    private static boolean isWave(byte[] h) {
        return h.length >= 12 && ascii(h, 0, "RIFF") && ascii(h, 8, "WAVE");
    }

    private static boolean hasId3Tag(byte[] h) {
        return h.length >= 3 && ascii(h, 0, "ID3");
    }

    /** An MPEG audio frame starts with 11 set bits. */
    private static boolean hasMpegFrameSync(byte[] h) {
        return h.length >= 2 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xE0) == 0xE0;
    }

    private static boolean ascii(byte[] h, int offset, String expected) {
        for (int i = 0; i < expected.length(); i++) {
            if (h[offset + i] != expected.charAt(i)) {
                return false;
            }
        }
        return true;
    }
}
