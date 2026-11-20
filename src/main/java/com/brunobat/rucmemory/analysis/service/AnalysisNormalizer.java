package com.brunobat.rucmemory.analysis.service;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.model.SegmentAnalysis;
import com.brunobat.rucmemory.analysis.model.UnusableModelOutputException;
import com.brunobat.rucmemory.catalog.model.ProgramType;

/**
 * Turns an analysis agent answer into stored program fields, enforcing the field rules the model may have ignored.
 */
public final class AnalysisNormalizer {

    /** Separators a model may still use to put several people in one guest entry. */
    private static final Pattern GUEST_SEPARATOR = Pattern.compile("\\s*[,;]\\s*|\\s+(?:e|and|&)\\s+");

    private static final Set<ProgramType> WITH_CONTENTS = Set.of(ProgramType.NEWS, ProgramType.INTERVIEW);

    private AnalysisNormalizer() {
    }

    /**
     * @throws UnusableModelOutputException when the reply is missing or its category is not one of the allowed ones
     */
    public static SegmentAnalysis normalize(AnalysisReply reply) {
        if (reply == null) {
            throw new UnusableModelOutputException("analysis returned nothing");
        }
        ProgramType category = category(reply.category());
        boolean withContents = WITH_CONTENTS.contains(category);
        String genre = "";
        if (category == ProgramType.MUSIC) {
            genre = text(reply.musicGenre());
            if (genre.isEmpty() || genre.equalsIgnoreCase(SegmentAnalysis.MISC_GENRE)) {
                genre = SegmentAnalysis.MISC_GENRE;
            }
        }
        List<String> headlines = withContents
                ? texts(reply.headlines()).limit(AnalysisAgentService.MAX_HEADLINES).toList()
                : List.of();
        return new SegmentAnalysis(text(reply.programName()), text(reply.author()), guests(reply.guests()),
                text(reply.soundTechnician()), category, genre, headlines,
                withContents ? text(reply.summary()) : "", reply.discrepancy(),
                reply.discrepancy() ? text(reply.discrepancyDetails()) : "");
    }

    private static ProgramType category(String value) {
        String name = text(value).toUpperCase(Locale.ROOT);
        return Arrays.stream(ProgramType.values()).filter(t -> t.name().equals(name)).findFirst()
                .orElseThrow(() -> new UnusableModelOutputException("unknown category '" + value + "'"));
    }

    private static List<String> guests(List<String> guests) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        texts(guests).flatMap(GUEST_SEPARATOR::splitAsStream).map(String::strip).filter(s -> !s.isEmpty())
                .forEach(names::add);
        return List.copyOf(names);
    }

    private static Stream<String> texts(List<String> values) {
        return values == null ? Stream.empty()
                : values.stream().filter(Objects::nonNull).map(String::strip).filter(s -> !s.isEmpty());
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }
}
