package com.brunobat.rucmemory.ingestion.repository;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import com.brunobat.rucmemory.analysis.model.FileAnalysis;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.ingestion.model.FileState;
import com.brunobat.rucmemory.transcription.model.Transcript;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectWriter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads and writes the JSON files kept for each broadcast file. Every write goes to a temporary file that is then
 * moved into place, so an interrupted process never leaves a half-written file behind.
 */
@ApplicationScoped
public class FileStateRepository {

    public static final String STATE_FILE = "state.json";
    static final String TRANSCRIPT = "transcript.json";
    static final String SEGMENTS = "segments.json";
    static final String ANALYSIS = "analysis.json";

    private final JsonMapper mapper;
    private final ObjectWriter writer;

    @Inject
    public FileStateRepository(JsonMapper mapper) {
        this.mapper = mapper;
        this.writer = mapper.writerWithDefaultPrettyPrinter();
    }

    public Optional<FileState> readState(Path fileDir) {
        return read(fileDir.resolve(STATE_FILE), FileState.class);
    }

    public void writeState(Path fileDir, FileState state) {
        write(fileDir.resolve(STATE_FILE), state);
    }

    public Optional<Transcript> readTranscript(Path fileDir) {
        return read(fileDir.resolve(TRANSCRIPT), Transcript.class);
    }

    public void writeTranscript(Path fileDir, Transcript transcript) {
        write(fileDir.resolve(TRANSCRIPT), transcript);
    }

    public boolean hasTranscript(Path fileDir) {
        return Files.isRegularFile(fileDir.resolve(TRANSCRIPT));
    }

    public void deleteSegments(Path fileDir) {
        delete(fileDir.resolve(SEGMENTS));
    }

    public void deleteAnalysis(Path fileDir) {
        delete(fileDir.resolve(ANALYSIS));
    }

    public Optional<SegmentPlan> readSegments(Path fileDir) {
        return read(fileDir.resolve(SEGMENTS), SegmentPlan.class);
    }

    public void writeSegments(Path fileDir, SegmentPlan plan) {
        write(fileDir.resolve(SEGMENTS), plan);
    }

    public Optional<FileAnalysis> readAnalysis(Path fileDir) {
        return read(fileDir.resolve(ANALYSIS), FileAnalysis.class);
    }

    public void writeAnalysis(Path fileDir, FileAnalysis analysis) {
        write(fileDir.resolve(ANALYSIS), analysis);
    }

    private static void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot delete " + file, e);
        }
    }

    <T> Optional<T> read(Path file, Class<T> type) {
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(mapper.readValue(file.toFile(), type));
        } catch (JacksonException e) {
            throw new UncheckedIOException("Cannot read " + file, new IOException(e));
        }
    }

    void write(Path file, Object value) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            writer.writeValue(tmp.toFile(), value);
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + file, e);
        } catch (JacksonException e) {
            throw new UncheckedIOException("Cannot write " + file, new IOException(e));
        }
    }
}
