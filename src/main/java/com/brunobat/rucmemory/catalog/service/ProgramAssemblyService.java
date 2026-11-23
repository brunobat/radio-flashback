package com.brunobat.rucmemory.catalog.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.logging.Logger;

import com.brunobat.rucmemory.analysis.model.FileAnalysis;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentAnalysis;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.broadcast.model.BroadcastFileName;
import com.brunobat.rucmemory.catalog.model.FilePrograms;
import com.brunobat.rucmemory.catalog.model.ProgramRecord;
import com.brunobat.rucmemory.processing.model.FileState;
import com.brunobat.rucmemory.processing.model.OutputLayout;
import com.brunobat.rucmemory.processing.model.Stage;
import com.brunobat.rucmemory.processing.repository.FileStateRepository;

/**
 * Builds the per-file catalogue rows from everything analysed so far under an output root, whether or not the source
 * files were part of the current run.
 */
@ApplicationScoped
public class ProgramAssemblyService {

    private static final Logger LOG = Logger.getLogger(ProgramAssemblyService.class);

    private final FileStateRepository repository;

    @Inject
    public ProgramAssemblyService(FileStateRepository repository) {
        this.repository = repository;
    }

    /** @return one entry per analysed file, ordered by file name time, then by folder */
    public List<FilePrograms> assemble(OutputLayout layout) {
        Path files = layout.filesDir();
        if (!Files.isDirectory(files)) {
            return List.of();
        }
        List<Path> dirs;
        try (Stream<Path> walk = Files.walk(files)) {
            dirs = walk.filter(p -> p.getFileName().toString().equals(FileStateRepository.STATE_FILE))
                    .map(Path::getParent).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot list " + files, e);
        }
        List<FilePrograms> result = new ArrayList<>();
        for (Path dir : dirs) {
            load(dir).ifPresent(result::add);
        }
        // the sort is stable, so equal times keep their folder order
        result.sort(Comparator.comparing(f -> f.name().start().toInstant()));
        return result;
    }

    private Optional<FilePrograms> load(Path dir) {
        Optional<FileState> state = repository.readState(dir);
        if (state.isEmpty() || state.get().stage() != Stage.ANALYZED) {
            return Optional.empty();
        }
        Optional<BroadcastFileName> name = BroadcastFileName.parse(state.get().originalFilename());
        List<PlannedSegment> segments = repository.readSegments(dir).map(SegmentPlan::segments).orElse(List.of());
        List<SegmentAnalysis> analyses = repository.readAnalysis(dir).map(FileAnalysis::segments).orElse(List.of());
        if (name.isEmpty() || segments.isEmpty() || segments.size() != analyses.size()) {
            LOG.warnf("%s is marked as analysed but its outputs are incomplete; it is left out of the export", dir);
            return Optional.empty();
        }
        List<ProgramRecord> records = new ArrayList<>();
        for (int i = 0; i < segments.size(); i++) {
            records.add(record(name.get(), i, segments.get(i), analyses.get(i)));
        }
        return Optional.of(new FilePrograms(name.get(), records, segments.get(0).touchesStart(),
                segments.get(segments.size() - 1).touchesEnd()));
    }

    static ProgramRecord record(BroadcastFileName name, int index, PlannedSegment s, SegmentAnalysis a) {
        String id = String.format("%s-%02d", name.baseName(), index + 1);
        return new ProgramRecord(id, List.of(name.fileName()), s.blockType(), a.category(), a.musicGenre(),
                a.programName(), a.author(), a.soundTechnician(), name.at(s.startSecond()), name.at(s.endSecond()),
                a.summary(), a.discrepancy(), a.discrepancyDetails(), a.guests(), a.headlines());
    }
}
