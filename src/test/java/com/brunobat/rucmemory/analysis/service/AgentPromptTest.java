package com.brunobat.rucmemory.analysis.service;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.brunobat.rucmemory.catalog.model.ProgramType;

import dev.langchain4j.service.SystemMessage;

class AgentPromptTest {

    /** Frequent Portuguese words that hardly ever occur in English text. */
    private static final List<String> PORTUGUESE_WORDS = List.of("não", "é", "você", "de", "que", "uma", "para",
            "com", "os", "das", "dos", "programa", "também");

    static Stream<String> systemMessages() {
        return Stream.of(SegmentationAgentService.class, AnalysisAgentService.class)
                .flatMap(type -> Stream.of(type.getDeclaredMethods()))
                .filter(m -> m.isAnnotationPresent(SystemMessage.class))
                .map(AgentPromptTest::text);
    }

    private static String text(Method method) {
        return String.join("\n", method.getAnnotation(SystemMessage.class).value());
    }

    @ParameterizedTest
    @MethodSource("systemMessages")
    void systemMessagesAreInEnglish(String message) {
        Matcher words = Pattern.compile("\\p{L}+").matcher(message.toLowerCase(Locale.ROOT));
        int total = 0;
        int portuguese = 0;
        while (words.find()) {
            total++;
            if (PORTUGUESE_WORDS.contains(words.group())) {
                portuguese++;
            }
        }
        assertTrue(total > 100, "system message too short to judge");
        assertTrue(portuguese * 100 / total < 2, portuguese + " Portuguese words in:\n" + message);
    }

    @ParameterizedTest
    @MethodSource("systemMessages")
    void systemMessagesHaveNoTemplateExpressions(String message) {
        // braces would be read as template expressions and fail or leak into the prompt
        assertTrue(message.indexOf('{') < 0 && message.indexOf('}') < 0, message);
    }

    @Test
    void segmentationNamesBothBlockTypesAndTheTouchFlags() {
        String message = SegmentationAgentService.SYSTEM_MESSAGE;
        for (String word : List.of("PROGRAM", "STATION_BREAK", "touchesStart", "touchesEnd", "publicity", "jingle",
                "hour marker")) {
            assertTrue(message.contains(word), word);
        }
    }

    @Test
    void analysisStatesEveryRule() {
        String message = AnalysisAgentService.SYSTEM_MESSAGE;
        for (ProgramType category : ProgramType.values()) {
            assertTrue(message.contains(category.name()), category.name());
        }
        for (String rule : List.of("misc", "at most 10", "2 to 5 sentences", "one person per list entry",
                "European Portuguese (Portugal)", "English names", "date or the time", "empty if never mentioned")) {
            assertTrue(message.contains(rule), rule);
        }
    }
}
