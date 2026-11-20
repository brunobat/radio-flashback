package com.brunobat.rucmemory.analysis.service;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static com.brunobat.rucmemory.analysis.model.BlockType.STATION_BREAK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.brunobat.rucmemory.analysis.model.BlockType;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.model.UnusableModelOutputException;

class SegmentPlanValidatorTest {

    private static PlannedSegment seg(double start, double end, BlockType type) {
        return new PlannedSegment(start, end, type, false, false);
    }

    @Test
    void fourBlockHourIsContiguousWithTouchFlagsAtTheEdges() {
        SegmentPlan plan = new SegmentPlan(List.of(seg(0, 30, STATION_BREAK), seg(30, 600, PROGRAM),
                seg(600, 3540, PROGRAM), seg(3540, 3599, STATION_BREAK)));

        List<PlannedSegment> result = SegmentPlanValidator.validate(plan, 3599).segments();

        assertEquals(List.of(STATION_BREAK, PROGRAM, PROGRAM, STATION_BREAK),
                result.stream().map(PlannedSegment::blockType).toList());
        for (int i = 1; i < result.size(); i++) {
            assertEquals(result.get(i - 1).endSecond(), result.get(i).startSecond());
        }
        assertEquals(List.of(true, false, false, false), result.stream().map(PlannedSegment::touchesStart).toList());
        assertEquals(List.of(false, false, false, true), result.stream().map(PlannedSegment::touchesEnd).toList());
    }

    @Test
    void singleProgramTouchesBothEnds() {
        PlannedSegment only = SegmentPlanValidator
                .validate(new SegmentPlan(List.of(seg(2, 3500, PROGRAM))), 3598).segments().get(0);

        assertEquals(new PlannedSegment(0, 3598, PROGRAM, true, true), only);
    }

    @Test
    void unsortedSegmentsWithGapsAreSortedAndClosed() {
        SegmentPlan plan = new SegmentPlan(List.of(seg(700, 3600, PROGRAM), seg(5, 650, PROGRAM)));

        List<PlannedSegment> result = SegmentPlanValidator.validate(plan, 3600).segments();

        assertEquals(List.of(new PlannedSegment(0, 650, PROGRAM, true, false),
                new PlannedSegment(650, 3600, PROGRAM, false, true)), result);
    }

    @Test
    void roundingOverlapIsClosedButARealOverlapIsRejected() {
        SegmentPlan rounding = new SegmentPlan(List.of(seg(0, 600.5, PROGRAM), seg(600, 3600, PROGRAM)));
        assertEquals(600.5, SegmentPlanValidator.validate(rounding, 3600).segments().get(1).startSecond());

        SegmentPlan overlapping = new SegmentPlan(List.of(seg(0, 900, PROGRAM), seg(600, 3600, PROGRAM)));
        assertThrows(UnusableModelOutputException.class, () -> SegmentPlanValidator.validate(overlapping, 3600));
    }

    @Test
    void emptyNegativeOrUntypedPlansAreRejected() {
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(new SegmentPlan(List.of()), 3600));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(null, 3600));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(new SegmentPlan(List.of(seg(-5, 10, PROGRAM))), 3600));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(new SegmentPlan(List.of(seg(10, 10, PROGRAM))), 3600));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(new SegmentPlan(List.of(seg(0, 10, null))), 3600));
    }

    @Test
    void planWithoutSpeechIsOneProgramOverTheHour() {
        assertEquals(new SegmentPlan(List.of(new PlannedSegment(0, 3600, PROGRAM, true, true))),
                SegmentPlanValidator.withoutSpeech());
    }
}
