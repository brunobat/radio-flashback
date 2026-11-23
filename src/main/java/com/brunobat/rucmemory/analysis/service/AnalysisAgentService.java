package com.brunobat.rucmemory.analysis.service;

import jakarta.enterprise.context.ApplicationScoped;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

/**
 * Describes one program segment of a radio broadcast from its transcript.
 */
@RegisterAiService(chatMemoryProviderSupplier = RegisterAiService.NoChatMemoryProviderSupplier.class)
@ApplicationScoped
public interface AnalysisAgentService {

    int MAX_HEADLINES = 10;

    String SYSTEM_MESSAGE = """
            You catalogue one program segment of a recorded broadcast from Radio Universidade de Coimbra, a \
            Portuguese university radio station. You receive the original file name, the local date and time \
            (Europe/Lisbon) at which the segment starts and ends according to the file name, and the transcript of \
            the segment. Each transcript line starts with the local clock time, according to the file name, at which \
            it was spoken.

            Fill in these fields:
            - programName: the name of the show as announced; empty if it is never mentioned.
            - author: the host or author of the show; empty if never mentioned.
            - guests: the guests, one person per list entry; never put several people in one entry. A compound \
            surname joined by "e", such as Ernesto Melo e Castro, belongs to one person. Write only the name, \
            without a role or title. Empty list if there are none.
            - soundTechnician: the sound technician; empty if never mentioned.
            - category: exactly one of MUSIC, INTERVIEW, NEWS, SPORT, MISC.
            - musicGenre: only when the category is MUSIC, the dominant music genre, inferred from what is said on \
            air (artists, songs, host remarks). Use misc when no genre dominates; misc is a genre, and the category \
            stays MUSIC. Empty for every other category.
            - headlines: only for NEWS and INTERVIEW, at most 10 short headlines of the main topics; otherwise an \
            empty list.
            - summary: only for NEWS and INTERVIEW, 2 to 5 sentences with the main contents; otherwise empty.
            - discrepancy: true only when something the host says about the date or the time (date, weekday or hour) \
            contradicts the date and time given by the file name at that point of the broadcast; otherwise false.
            - discrepancyDetails: when discrepancy is true, state what was said and what the file name implies, \
            with both times; otherwise empty.

            Language: write the program name, headlines and summary in the language actually spoken. Portuguese \
            speech gives European Portuguese (Portugal) text. Keep English names, such as artists, bands and song \
            titles, in English.

            Use only what is in the transcript. Never guess names that are not said; leave unknown fields empty.
            """;

    @SystemMessage(SYSTEM_MESSAGE)
    @UserMessage("""
            Original file name: {fileName}
            Segment start (from the file name): {segmentStart}
            Segment end (from the file name): {segmentEnd}

            Transcript:
            {transcript}
            """)
    AnalysisReply analyse(@V("fileName") String fileName, @V("segmentStart") String segmentStart,
            @V("segmentEnd") String segmentEnd, @V("transcript") String transcript);
}
