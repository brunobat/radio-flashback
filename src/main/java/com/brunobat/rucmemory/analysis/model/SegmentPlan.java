package com.brunobat.rucmemory.analysis.model;

import java.util.List;

/**
 * The consecutive segments of one hour file, persisted as {@code segments.json}.
 */
public record SegmentPlan(List<PlannedSegment> segments) {

    public SegmentPlan {
        segments = segments == null ? List.of() : List.copyOf(segments);
    }
}
