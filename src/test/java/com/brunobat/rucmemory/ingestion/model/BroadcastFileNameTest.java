package com.brunobat.rucmemory.ingestion.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BroadcastFileNameTest {

    private static String at(String fileName, double offset) {
        return BroadcastFileName.format(BroadcastFileName.parse(fileName).orElseThrow().at(offset));
    }

    @Test
    void winterTimeWithFractionalOffsetIsTruncated() {
        assertEquals("2004-03-16T01:00:11+00:00", at("20040316000011.wav", 3600.9));
    }

    @Test
    void summerTimeRollsOverMidnight() {
        assertEquals("2004-07-26T00:01:00+01:00", at("20040725235900.wav", 120));
    }

    @Test
    void repeatedAutumnHourUsesEarlierOffsetAndElapsedTime() {
        BroadcastFileName name = BroadcastFileName.parse("20041031013000.wav").orElseThrow();
        assertEquals("2004-10-31T01:30:00+01:00", BroadcastFileName.format(name.start()));
        assertEquals("2004-10-31T01:30:00+00:00", at("20041031013000.wav", 3600));
    }

    @Test
    void skippedSpringHourIsShiftedForward() {
        assertEquals("2004-03-28T02:30:00+01:00", at("20040328013000.wav", 0));
    }

    @Test
    void uppercaseExtensionIsAccepted() {
        BroadcastFileName name = BroadcastFileName.parse("20040316000011.WAV").orElseThrow();
        assertEquals("20040316000011", name.baseName());
    }

    @ParameterizedTest
    @ValueSource(strings = { "notes.txt", "2004031600.wav", "20041340000000.wav", "20040230000000.wav",
            "20040316250000.wav", "20040316000011.mp3", "x20040316000011.wav", "20040316000011.wav.bak" })
    void invalidNamesAreRejected(String fileName) {
        assertTrue(BroadcastFileName.parse(fileName).isEmpty());
    }
}
