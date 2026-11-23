package com.brunobat.rucmemory.analysis.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.model.SegmentAnalysis;
import com.brunobat.rucmemory.analysis.model.UnusableModelOutputException;
import com.brunobat.rucmemory.catalog.model.ProgramType;

class AnalysisNormalizerTest {

    private static AnalysisReply reply(String category, String genre, List<String> guests, List<String> headlines,
            String summary, boolean discrepancy, String details) {
        return new AnalysisReply(" Fora de Órbita ", " João Silva ", guests, null, category, genre, headlines, summary,
                discrepancy, details);
    }

    @Test
    void valuesAreTrimmedAndMissingOnesBecomeEmpty() {
        SegmentAnalysis a = AnalysisNormalizer.normalize(reply("NEWS", null, null, null, null, false, null));

        assertEquals("Fora de Órbita", a.programName());
        assertEquals("João Silva", a.author());
        assertEquals("", a.soundTechnician());
        assertEquals(List.of(), a.guests());
        assertEquals(List.of(), a.headlines());
        assertEquals("", a.summary());
    }

    @Test
    void guestsAreOnePersonPerEntry() {
        SegmentAnalysis a = AnalysisNormalizer.normalize(reply("INTERVIEW", null,
                List.of("Pedro Gomes e Maria Reis", " ", "Ana Lopes, Rui Costa", "Pedro Gomes"), null, "", false, ""));

        assertEquals(List.of("Pedro Gomes", "Maria Reis", "Ana Lopes", "Rui Costa"), a.guests());
    }

    @Test
    void singleGuestsWithSeparatorsInTheirNameStayWhole() {
        SegmentAnalysis a = AnalysisNormalizer.normalize(reply("INTERVIEW", null, List.of("Ernesto Melo e Castro",
                "Pedro Gomes, presidente da AAC", "Sophia de Mello Breyner Andresen"), null, "", false, ""));

        assertEquals(List.of("Ernesto Melo e Castro", "Pedro Gomes, presidente da AAC",
                "Sophia de Mello Breyner Andresen"), a.guests());
    }

    @Test
    void severalPeopleInOneEntryAreSplitWhenEveryPartIsAName() {
        assertEquals(List.of("Ana", "Rui"), AnalysisNormalizer.people("Ana e Rui").toList());
        assertEquals(List.of("José Mário Branco", "Sérgio Godinho"),
                AnalysisNormalizer.people("José Mário Branco & Sérgio Godinho").toList());
        assertEquals(List.of("Maria de Lurdes Pintasilgo", "Rui Costa"),
                AnalysisNormalizer.people("Maria de Lurdes Pintasilgo; Rui Costa").toList());
        assertEquals(List.of("Rui Costa e amigos"), AnalysisNormalizer.people("Rui Costa e amigos").toList());
    }

    @Test
    void categoryMustBeOneOfTheFive() {
        assertEquals(ProgramType.SPORT,
                AnalysisNormalizer.normalize(reply(" sport ", null, null, null, null, false, null)).category());
        assertThrows(UnusableModelOutputException.class,
                () -> AnalysisNormalizer.normalize(reply("TALK_SHOW", null, null, null, null, false, null)));
        assertThrows(UnusableModelOutputException.class,
                () -> AnalysisNormalizer.normalize(reply(null, null, null, null, null, false, null)));
        assertThrows(UnusableModelOutputException.class, () -> AnalysisNormalizer.normalize(null));
    }

    @Test
    void musicWithoutADominantGenreIsMiscGenreNotMiscCategory() {
        SegmentAnalysis blank = AnalysisNormalizer.normalize(reply("MUSIC", " ", null, null, null, false, null));
        SegmentAnalysis named = AnalysisNormalizer.normalize(reply("MUSIC", "MISC", null, null, null, false, null));
        SegmentAnalysis jazz = AnalysisNormalizer.normalize(reply("MUSIC", " jazz ", null, null, null, false, null));

        assertEquals(ProgramType.MUSIC, blank.category());
        assertEquals("misc", blank.musicGenre());
        assertEquals("misc", named.musicGenre());
        assertEquals("jazz", jazz.musicGenre());
    }

    @Test
    void genreIsEmptyOutsideMusic() {
        assertEquals("", AnalysisNormalizer.normalize(reply("NEWS", "rock", null, null, null, false, null))
                .musicGenre());
    }

    @Test
    void headlinesAreCutToTenAndOnlyKeptForNewsAndInterviews() {
        List<String> twelve = IntStream.rangeClosed(1, 12).mapToObj(i -> "Título " + i).toList();

        SegmentAnalysis news = AnalysisNormalizer.normalize(reply("NEWS", null, null, twelve, "Resumo.", false, null));
        SegmentAnalysis music = AnalysisNormalizer.normalize(reply("MUSIC", null, null, twelve, "Resumo.", false,
                null));

        assertEquals(twelve.subList(0, 10), news.headlines());
        assertEquals("Resumo.", news.summary());
        assertEquals(List.of(), music.headlines());
        assertEquals("", music.summary());
    }

    @Test
    void discrepancyDetailsAreKeptOnlyForADiscrepancy() {
        assertEquals("", AnalysisNormalizer.normalize(reply("MISC", null, null, null, null, false, "nada"))
                .discrepancyDetails());
        assertEquals("Disse 02:00; o ficheiro indica 00:05.", AnalysisNormalizer
                .normalize(reply("MISC", null, null, null, null, true, " Disse 02:00; o ficheiro indica 00:05. "))
                .discrepancyDetails());
    }
}
