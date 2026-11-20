package com.brunobat.rucmemory.analysis.model;

import java.util.List;

import com.brunobat.rucmemory.catalog.model.ProgramType;

/**
 * Validated program fields of one segment, persisted in {@code analysis.json}. Unknown values are empty strings.
 *
 * @param guests one person per entry
 * @param musicGenre dominant genre for {@code MUSIC}, {@code misc} when none dominates, otherwise empty
 * @param headlines up to 10, only for {@code NEWS} and {@code INTERVIEW}
 * @param summary 2–5 sentences, only for {@code NEWS} and {@code INTERVIEW}
 * @param discrepancy whether what is said about the date or time contradicts the file name
 * @param discrepancyDetails what was said and what the file name implies, when there is a discrepancy
 */
public record SegmentAnalysis(String programName, String author, List<String> guests, String soundTechnician,
        ProgramType category, String musicGenre, List<String> headlines, String summary, boolean discrepancy,
        String discrepancyDetails) {

    public static final String MISC_GENRE = "misc";

    public SegmentAnalysis {
        guests = guests == null ? List.of() : List.copyOf(guests);
        headlines = headlines == null ? List.of() : List.copyOf(headlines);
    }

    /** Fixed analysis for a station break: no program fields are captured. */
    public static SegmentAnalysis stationBreak() {
        return new SegmentAnalysis("", "", List.of(), "", ProgramType.MISC, "", List.of(), "", false, "");
    }

    /** Analysis of a file with no speech at all: music whose genre cannot be told. */
    public static SegmentAnalysis musicWithoutSpeech() {
        return new SegmentAnalysis("", "", List.of(), "", ProgramType.MUSIC, MISC_GENRE, List.of(), "", false, "");
    }
}
