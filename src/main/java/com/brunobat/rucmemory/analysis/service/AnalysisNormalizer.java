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

    /** Separators a model may still use to put several people in one guest entry; see {@link #people}. */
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
        texts(guests).flatMap(AnalysisNormalizer::people).forEach(names::add);
        return List.copyOf(names);
    }

    /**
     * Splits an entry that still lists several people, such as {@code "Pedro Gomes e Maria Reis"}. The entry is kept
     * whole unless every part looks like a person's name, so a compound surname ({@code "Ernesto Melo e Castro"}) or
     * a name followed by a role ({@code "Pedro Gomes, presidente da AAC"}) stays one guest.
     */
    static Stream<String> people(String entry) {
        List<String> parts = GUEST_SEPARATOR.splitAsStream(entry).map(String::strip).filter(p -> !p.isEmpty())
                .toList();
        if (parts.size() < 2 || !parts.stream().allMatch(AnalysisNormalizer::startsCapitalised)) {
            return Stream.of(entry);
        }
        // mixing a full name with a single word is how compound surnames look once split, so it is not split
        boolean allFullNames = parts.stream().allMatch(p -> p.contains(" "));
        boolean allSingleNames = parts.stream().noneMatch(p -> p.contains(" "));
        return allFullNames || allSingleNames ? parts.stream() : Stream.of(entry);
    }

    private static boolean startsCapitalised(String part) {
        return Character.isUpperCase(part.codePointAt(0));
    }

    private static Stream<String> texts(List<String> values) {
        return values == null ? Stream.empty()
                : values.stream().filter(Objects::nonNull).map(String::strip).filter(s -> !s.isEmpty());
    }

    private static String text(String value) {
        return value == null ? "" : value.strip();
    }
}
