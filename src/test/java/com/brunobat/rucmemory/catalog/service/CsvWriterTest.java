package com.brunobat.rucmemory.catalog.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class CsvWriterTest {

    /** A plain RFC 4180 reader with {@code ;} as separator, independent of the writer. */
    private static List<List<String>> parse(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ';') {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
                i++;
            } else {
                field.append(c);
            }
        }
        return rows;
    }

    @Test
    void awkwardTextRoundTripsThroughACsvParser() {
        String summary = "A reitoria diz: \"obras; já!\"\nE continua amanhã.";
        byte[] bytes = CsvWriter.document(List.of("program_id", "summary"),
                List.of(List.of("20040316000011-02", summary), List.of("20040316000011-03", "")));

        String text = new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        assertEquals(List.of(List.of("program_id", "summary"), List.of("20040316000011-02", summary),
                List.of("20040316000011-03", "")), parse(text));
    }

    @Test
    void fileStartsWithAByteOrderMarkAndEndsLinesWithCrLf() {
        byte[] bytes = CsvWriter.document(List.of("a", "b"), List.of(List.of("Órbita", "x")));

        assertArrayEquals(new byte[] { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF }, Arrays.copyOf(bytes, 3));
        assertEquals("a;b\r\nÓrbita;x\r\n", new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8));
    }

    @Test
    void onlyFieldsThatNeedItAreQuoted() {
        assertEquals("plain", CsvWriter.field("plain"));
        assertEquals("\"a;b\"", CsvWriter.field("a;b"));
        assertEquals("\"say \"\"hi\"\"\"", CsvWriter.field("say \"hi\""));
        assertEquals("\"line\r\nbreak\"", CsvWriter.field("line\r\nbreak"));
        assertEquals("", CsvWriter.field(null));
    }
}
