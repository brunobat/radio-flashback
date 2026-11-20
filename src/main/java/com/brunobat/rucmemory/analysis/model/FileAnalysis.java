package com.brunobat.rucmemory.analysis.model;

import java.util.List;
import java.util.stream.Stream;

/**
 * Analyses of the segments of one file, persisted as {@code analysis.json}. Entry {@code i} belongs to segment
 * {@code i} of {@code segments.json}; the list grows one segment at a time, so a shorter list than the plan means the
 * remaining segments are still to be analysed.
 */
public record FileAnalysis(List<SegmentAnalysis> segments) {

    public FileAnalysis {
        segments = segments == null ? List.of() : List.copyOf(segments);
    }

    public FileAnalysis plus(SegmentAnalysis next) {
        return new FileAnalysis(Stream.concat(segments.stream(), Stream.of(next))
                .toList());
    }
}
