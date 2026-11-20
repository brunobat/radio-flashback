package com.brunobat.rucmemory.analysis.service;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import com.brunobat.rucmemory.broadcast.model.BroadcastFileName;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;

/**
 * Renders transcript pieces as the line-per-piece text given to the agents.
 */
public final class TranscriptFormatter {

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private TranscriptFormatter() {
    }

    /** One {@code [start-end] text} line per piece, offsets in seconds from the start of the file. */
    public static String timeCoded(List<TranscriptPiece> pieces) {
        return pieces.stream()
                .map(p -> String.format(Locale.ROOT, "[%.1f-%.1f] %s", p.startSecond(), p.endSecond(), p.text()))
                .collect(Collectors.joining("\n"));
    }

    /** One {@code [HH:mm:ss] text} line per piece, with the Lisbon clock time implied by the file name. */
    public static String clockTimed(List<TranscriptPiece> pieces, BroadcastFileName name) {
        return pieces.stream()
                .map(p -> "[" + CLOCK.format(name.at(p.startSecond())) + "] " + p.text())
                .collect(Collectors.joining("\n"));
    }

    /**
     * The pieces that start inside {@code [start, end)}; when {@code last} is set, pieces starting at or after
     * {@code end} are included too, so every piece belongs to exactly one segment of a plan.
     */
    public static List<TranscriptPiece> slice(Transcript transcript, double start, double end, boolean last) {
        return transcript.pieces().stream()
                .filter(p -> p.startSecond() >= start && (last || p.startSecond() < end))
                .toList();
    }

    /** Seconds covered by the transcript, rounded up; 0 when it has no pieces. */
    public static long durationSeconds(Transcript transcript) {
        return (long) Math.ceil(transcript.pieces().stream().mapToDouble(TranscriptPiece::endSecond).max().orElse(0));
    }
}
