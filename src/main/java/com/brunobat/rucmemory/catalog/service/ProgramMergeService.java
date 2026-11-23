package com.brunobat.rucmemory.catalog.service;

import java.text.Normalizer;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import com.brunobat.rucmemory.analysis.model.BlockType;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;
import com.brunobat.rucmemory.catalog.model.FilePrograms;
import com.brunobat.rucmemory.catalog.model.ProgramRecord;
import com.brunobat.rucmemory.config.RucConfig;
import com.brunobat.rucmemory.ingestion.model.BroadcastFileName;

/**
 * Joins a program cut by the hour boundary into one row: the last segment of a file and the first segment of the next
 * file are merged when the files are consecutive, both segments are programs touching that boundary, and they are
 * recognisably the same program. Merges chain across any number of files.
 */
@ApplicationScoped
public class ProgramMergeService {

    private static final Duration HOUR = Duration.ofHours(1);
    static final String DETAILS_SEPARATOR = " / ";

    private final Duration tolerance;

    @Inject
    public ProgramMergeService(RucConfig config) {
        this(config.boundaryTolerance());
    }

    public ProgramMergeService(Duration tolerance) {
        this.tolerance = tolerance;
    }

    /**
     * @param files analysed files in time order
     * @return every row, merged where applicable, in file and segment order
     */
    public List<ProgramRecord> merge(List<FilePrograms> files) {
        List<ProgramRecord> result = new ArrayList<>();
        // the last row of the previous file, held back because the next file may continue it
        ProgramRecord open = null;
        boolean openTouchesEnd = false;
        BroadcastFileName previous = null;
        for (FilePrograms file : files) {
            List<ProgramRecord> rows = file.records();
            int from = 0;
            if (open != null && openTouchesEnd && file.firstTouchesStart() && consecutive(previous, file.name())
                    && sameProgram(open, rows.get(0))) {
                open = combine(open, rows.get(0));
                from = 1;
            } else if (open != null) {
                result.add(open);
                open = null;
            }
            if (from < rows.size()) {
                if (open != null) {
                    result.add(open);
                }
                result.addAll(rows.subList(from, rows.size() - 1));
                open = rows.get(rows.size() - 1);
            }
            openTouchesEnd = file.lastTouchesEnd();
            previous = file.name();
        }
        if (open != null) {
            result.add(open);
        }
        return result;
    }

    boolean consecutive(BroadcastFileName earlier, BroadcastFileName later) {
        Duration gap = Duration.between(earlier.start().toInstant(), later.start().toInstant());
        return gap.minus(HOUR).abs().compareTo(tolerance) <= 0;
    }

    static boolean sameProgram(ProgramRecord a, ProgramRecord b) {
        if (a.blockType() != BlockType.PROGRAM || b.blockType() != BlockType.PROGRAM) {
            return false;
        }
        String nameA = key(a.programName());
        String nameB = key(b.programName());
        if (!nameA.isEmpty() || !nameB.isEmpty()) {
            return nameA.equals(nameB);
        }
        return key(a.author()).equals(key(b.author())) && a.category() == b.category();
    }

    /** Case- and accent-insensitive form of a name, with spacing collapsed. */
    static String key(String value) {
        String stripped = Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return stripped.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    static ProgramRecord combine(ProgramRecord a, ProgramRecord b) {
        List<String> details = Stream.of(a, b).filter(ProgramRecord::discrepancy)
                .map(ProgramRecord::discrepancyDetails).filter(d -> !d.isEmpty()).toList();
        return new ProgramRecord(a.programId(), union(a.sourceFiles(), b.sourceFiles(), Integer.MAX_VALUE),
                a.blockType(), a.category(), first(a.musicGenre(), b.musicGenre()),
                first(a.programName(), b.programName()), first(a.author(), b.author()),
                first(a.soundTechnician(), b.soundTechnician()), a.start(), b.end(), first(a.summary(), b.summary()),
                a.discrepancy() || b.discrepancy(), String.join(DETAILS_SEPARATOR, details),
                union(a.guests(), b.guests(), Integer.MAX_VALUE),
                union(a.headlines(), b.headlines(), AnalysisAgentService.MAX_HEADLINES));
    }

    private static String first(String a, String b) {
        return a.isEmpty() ? b : a;
    }

    private static List<String> union(List<String> a, List<String> b, int limit) {
        LinkedHashSet<String> all = new LinkedHashSet<>(a);
        all.addAll(b);
        return all.stream().limit(limit).toList();
    }
}
