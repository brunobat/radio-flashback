package com.brunobat.rucmemory.e2e;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static com.brunobat.rucmemory.analysis.model.BlockType.STATION_BREAK;

import java.util.List;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;

/**
 * Canned segment plans for the fixture tree, standing in for the model.
 */
@Alternative
@ApplicationScoped
public class FakeSegmentationAgentService implements SegmentationAgentService {

    static final Map<String, SegmentPlan> BY_FILE = Map.of(
            "20040316230000.wav", new SegmentPlan(List.of(
                    new PlannedSegment(0, 60, STATION_BREAK, true, false),
                    new PlannedSegment(60, 3600, PROGRAM, false, true))),
            "20040317000000.wav", new SegmentPlan(List.of(
                    new PlannedSegment(0, 1800, PROGRAM, true, false),
                    new PlannedSegment(1800, 1860, STATION_BREAK, false, false),
                    new PlannedSegment(1860, 3600, PROGRAM, false, true))));

    @Override
    public SegmentPlan segment(String fileName, long durationSeconds, String transcript) {
        return BY_FILE.get(fileName);
    }
}
