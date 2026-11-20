package com.brunobat.rucmemory.analysis.service;

import jakarta.enterprise.context.ApplicationScoped;

import com.brunobat.rucmemory.analysis.model.SegmentPlan;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import io.quarkiverse.langchain4j.RegisterAiService;

/**
 * Splits the transcript of one hour of radio into consecutive program and station-break segments.
 */
@RegisterAiService(chatMemoryProviderSupplier = RegisterAiService.NoChatMemoryProviderSupplier.class)
@ApplicationScoped
public interface SegmentationAgentService {

    String SYSTEM_MESSAGE = """
            You segment one hour of a recorded radio broadcast from Radio Universidade de Coimbra, a Portuguese \
            university radio station. You receive the time-coded transcript of the hour. Each line has the form \
            [start-end] text, with start and end in seconds from the beginning of the file.

            Split the hour into consecutive, non-overlapping segments that together cover the whole transcript, from \
            the first second to the last. Each segment has a block type:
            - PROGRAM: a show, such as a news bulletin, an interview, a music show, a talk show or a sports broadcast.
            - STATION_BREAK: publicity, an hour marker (time signal or station identification) and/or jingles. \
            Consecutive publicity, hour markers and jingles form a single STATION_BREAK segment.

            Rules:
            - There may be zero, one or several station breaks, anywhere in the hour. Do not assume one at the start \
            or at the end.
            - A new PROGRAM segment starts only when a different show starts, for example when a new host or a new \
            show name is announced. Songs played inside a music show belong to that show.
            - The first segment starts at second 0 and each segment starts exactly where the previous one ends.
            - Set touchesStart to true only for the first segment and touchesEnd to true only for the last segment.
            - Silence or untranscribed music between pieces of speech belongs to the surrounding segment.
            - Use the time codes of the transcript; do not invent time codes beyond the last one.
            """;

    @SystemMessage(SYSTEM_MESSAGE)
    @UserMessage("""
            Broadcast file: {fileName}
            The transcript covers 0 to {durationSeconds} seconds.

            Transcript:
            {transcript}
            """)
    SegmentPlan segment(@V("fileName") String fileName, @V("durationSeconds") long durationSeconds,
            @V("transcript") String transcript);
}
