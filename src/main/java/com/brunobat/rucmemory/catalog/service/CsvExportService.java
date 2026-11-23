package com.brunobat.rucmemory.catalog.service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import com.brunobat.rucmemory.broadcast.model.BroadcastFileName;
import com.brunobat.rucmemory.catalog.model.ProgramRecord;
import com.brunobat.rucmemory.processing.model.OutputLayout;

/**
 * Regenerates {@code programs.csv}, {@code guests.csv} and {@code headlines.csv} from every analysed file under an
 * output root. The same analysed files always give byte-identical CSVs.
 */
@ApplicationScoped
public class CsvExportService {

    public static final String PROGRAMS = "programs.csv";
    public static final String GUESTS = "guests.csv";
    public static final String HEADLINES = "headlines.csv";

    static final List<String> PROGRAM_COLUMNS = List.of("program_id", "source_files", "block_type", "category",
            "music_genre", "program_name", "author", "sound_technician", "start_time", "end_time", "summary",
            "discrepancy", "discrepancy_details");
    static final List<String> GUEST_COLUMNS = List.of("program_id", "guest");
    static final List<String> HEADLINE_COLUMNS = List.of("program_id", "position", "headline");

    /** Joins the source files of a program inside its single {@code source_files} cell. */
    static final String SOURCE_FILE_SEPARATOR = "|";

    private final ProgramAssemblyService assembly;
    private final ProgramMergeService merge;

    @Inject
    public CsvExportService(ProgramAssemblyService assembly, ProgramMergeService merge) {
        this.assembly = assembly;
        this.merge = merge;
    }

    /** @return how many rows {@code programs.csv} now holds */
    public int export(OutputLayout layout) {
        List<ProgramRecord> programs = new ArrayList<>(merge.merge(assembly.assemble(layout)));
        programs.sort(Comparator.comparing((ProgramRecord p) -> p.start().toInstant())
                .thenComparing(ProgramRecord::programId));

        List<List<String>> programRows = new ArrayList<>();
        List<List<String>> guestRows = new ArrayList<>();
        List<List<String>> headlineRows = new ArrayList<>();
        for (ProgramRecord p : programs) {
            programRows.add(List.of(p.programId(), String.join(SOURCE_FILE_SEPARATOR, p.sourceFiles()),
                    p.blockType().name(), p.category().name(), p.musicGenre(), p.programName(), p.author(),
                    p.soundTechnician(), BroadcastFileName.format(p.start()), BroadcastFileName.format(p.end()),
                    p.summary(), String.valueOf(p.discrepancy()), p.discrepancyDetails()));
            p.guests().forEach(g -> guestRows.add(List.of(p.programId(), g)));
            for (int i = 0; i < p.headlines().size(); i++) {
                headlineRows.add(List.of(p.programId(), String.valueOf(i + 1), p.headlines().get(i)));
            }
        }
        Path dir = layout.csvDir();
        write(dir.resolve(PROGRAMS), CsvWriter.document(PROGRAM_COLUMNS, programRows));
        write(dir.resolve(GUESTS), CsvWriter.document(GUEST_COLUMNS, guestRows));
        write(dir.resolve(HEADLINES), CsvWriter.document(HEADLINE_COLUMNS, headlineRows));
        return programRows.size();
    }

    private static void write(Path file, byte[] content) {
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.write(tmp, content);
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot write " + file, e);
        }
    }
}
