package com.brunobat.rucmemory.ingestion.model;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A broadcast file name of the form {@code yyyyMMddHHmmss.wav}, interpreted as Europe/Lisbon local time.
 */
public record BroadcastFileName(String fileName, ZonedDateTime start) {

    public static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

    /** ISO-8601 with an explicit numeric offset, always {@code +00:00} rather than {@code Z}. */
    public static final DateTimeFormatter OUTPUT_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssxxx");

    private static final Pattern NAME = Pattern.compile("^(\\d{14})\\.(?i:wav)$");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
            .withResolverStyle(ResolverStyle.STRICT);

    /**
     * Parses a file name. Times in the repeated autumn hour take the earlier (summer) offset; times in the
     * skipped spring hour are moved forward by the length of the gap.
     */
    public static Optional<BroadcastFileName> parse(String fileName) {
        Matcher matcher = NAME.matcher(fileName);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            LocalDateTime local = LocalDateTime.parse(matcher.group(1), STAMP);
            return Optional.of(new BroadcastFileName(fileName, ZonedDateTime.ofLocal(local, LISBON, null)));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    /** File name without the extension, e.g. {@code 20040316000011}. */
    public String baseName() {
        return fileName.substring(0, fileName.length() - ".wav".length());
    }

    /**
     * Absolute Lisbon time at an elapsed offset into the file; fractional seconds are truncated. The offset is
     * applied to the instant so midnight, month ends and daylight-saving changes come out right.
     */
    public ZonedDateTime at(double offsetSeconds) {
        return start.toInstant().plusSeconds((long) offsetSeconds).atZone(LISBON);
    }

    public static String format(ZonedDateTime time) {
        return OUTPUT_FORMAT.format(time);
    }
}
