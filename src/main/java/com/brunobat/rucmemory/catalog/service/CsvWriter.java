package com.brunobat.rucmemory.catalog.service;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Writes CSV as spreadsheet applications in Portugal expect it: {@code ;} as separator, CRLF line endings, and a UTF-8
 * byte order mark so accented text is shown correctly. A field is quoted only when it contains the separator, a quote
 * or a line break; quotes inside are doubled.
 */
public final class CsvWriter {

    public static final char SEPARATOR = ';';
    static final String LINE_END = "\r\n";
    static final byte[] BOM = { (byte) 0xEF, (byte) 0xBB, (byte) 0xBF };

    private CsvWriter() {
    }

    /** The whole file: BOM, header row, then one line per row, every line ending in CRLF. */
    public static byte[] document(List<String> header, List<List<String>> rows) {
        StringBuilder text = new StringBuilder(line(header));
        rows.forEach(row -> text.append(line(row)));
        byte[] body = text.toString().getBytes(StandardCharsets.UTF_8);
        byte[] result = new byte[BOM.length + body.length];
        System.arraycopy(BOM, 0, result, 0, BOM.length);
        System.arraycopy(body, 0, result, BOM.length, body.length);
        return result;
    }

    static String line(List<String> fields) {
        return fields.stream().map(CsvWriter::field).collect(Collectors.joining(String.valueOf(SEPARATOR)))
                + LINE_END;
    }

    static String field(String value) {
        if (value == null) {
            return "";
        }
        boolean quote = value.indexOf(SEPARATOR) >= 0 || value.indexOf('"') >= 0 || value.indexOf('\r') >= 0
                || value.indexOf('\n') >= 0;
        return quote ? '"' + value.replace("\"", "\"\"") + '"' : value;
    }
}
