package com.brunobat.rucmemory.catalog.model;

import java.time.ZonedDateTime;
import java.util.List;

import com.brunobat.rucmemory.analysis.model.BlockType;

/**
 * One row of the catalogue: a program or a station break, possibly spanning several hour files.
 *
 * @param programId first source file base name, {@code -}, and the 2-digit segment ordinal in that file
 * @param sourceFiles every file the program spans, in time order
 */
public record ProgramRecord(String programId, List<String> sourceFiles, BlockType blockType, ProgramType category,
        String musicGenre, String programName, String author, String soundTechnician, ZonedDateTime start,
        ZonedDateTime end, String summary, boolean discrepancy, String discrepancyDetails, List<String> guests,
        List<String> headlines) {

    public ProgramRecord {
        sourceFiles = List.copyOf(sourceFiles);
        guests = List.copyOf(guests);
        headlines = List.copyOf(headlines);
    }
}
