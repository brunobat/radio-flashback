package com.brunobat.rucmemory.analysis.service;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static com.brunobat.rucmemory.analysis.model.BlockType.STATION_BREAK;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.brunobat.rucmemory.analysis.model.BlockType;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.model.UnusableModelOutputException;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;

class SegmentPlanValidatorTest {

    /** A transcript with one spoken piece starting at each given second, each 5 s long, ending at {@code end}. */
    private static Transcript speech(double end, double... starts) {
        List<TranscriptPiece> pieces = new ArrayList<>();
        for (double start : starts) {
            pieces.add(new TranscriptPiece(start, Math.min(start + 5, end), "Fala-se aqui."));
        }
        pieces.add(new TranscriptPiece(end - 1, end, "Fim."));
        return new Transcript("pt", pieces);
    }

    private static PlannedSegment seg(double start, double end, BlockType type) {
        return new PlannedSegment(start, end, type, false, false);
    }

    @Test
    void fourBlockHourIsContiguousWithTouchFlagsAtTheEdges() {
        SegmentPlan plan = new SegmentPlan(List.of(seg(0, 30, STATION_BREAK), seg(30, 600, PROGRAM),
                seg(600, 3540, PROGRAM), seg(3540, 3599, STATION_BREAK)));

        List<PlannedSegment> result = SegmentPlanValidator.validate(plan, speech(3599, 0, 30, 600, 3540)).segments();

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
                .validate(new SegmentPlan(List.of(seg(2, 3597.5, PROGRAM))), speech(3598, 2, 1800)).segments().get(0);

        assertEquals(new PlannedSegment(0, 3598, PROGRAM, true, true), only);
    }

    @Test
    void unsortedSegmentsWithGapsAreSortedAndClosed() {
        SegmentPlan plan = new SegmentPlan(List.of(seg(700, 3600, PROGRAM), seg(5, 650, PROGRAM)));

        List<PlannedSegment> result = SegmentPlanValidator.validate(plan, speech(3600, 5, 700)).segments();

        assertEquals(List.of(new PlannedSegment(0, 650, PROGRAM, true, false),
                new PlannedSegment(650, 3600, PROGRAM, false, true)), result);
    }

    @Test
    void roundingOverlapIsClosedButARealOverlapIsRejected() {
        SegmentPlan rounding = new SegmentPlan(List.of(seg(0, 600.5, PROGRAM), seg(600, 3600, PROGRAM)));
        assertEquals(600.5,
                SegmentPlanValidator.validate(rounding, speech(3600, 0, 600)).segments().get(1).startSecond());

        SegmentPlan overlapping = new SegmentPlan(List.of(seg(0, 900, PROGRAM), seg(600, 3600, PROGRAM)));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(overlapping, speech(3600, 0, 600)));
    }

    @Test
    void emptyNegativeOrUntypedPlansAreRejected() {
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(new SegmentPlan(List.of()), speech(3600, 0)));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(null, speech(3600, 0)));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(new SegmentPlan(List.of(seg(-5, 10, PROGRAM))),
                        speech(3600, 0)));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(new SegmentPlan(List.of(seg(10, 10, PROGRAM))),
                        speech(3600, 0)));
        assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(new SegmentPlan(List.of(seg(0, 10, null))), speech(3600, 0)));
    }

    @Test
    void largeGapWithoutSpeechIsClosed() {
        // untranscribed music between 120 s and 1800 s goes with the following segment
        List<PlannedSegment> result = SegmentPlanValidator.validate(
                new SegmentPlan(List.of(seg(0, 120, PROGRAM), seg(1800, 3600, STATION_BREAK))),
                speech(3600, 0, 60, 1800)).segments();

        assertEquals(new PlannedSegment(120, 3600, STATION_BREAK, false, true), result.get(1));
    }

    @Test
    void gapWithSpeechInItIsRejected() {
        SegmentPlan plan = new SegmentPlan(List.of(seg(0, 120, PROGRAM), seg(1800, 3600, STATION_BREAK)));

        UnusableModelOutputException e = assertThrows(UnusableModelOutputException.class,
                () -> SegmentPlanValidator.validate(plan, speech(3600, 0, 900, 1800)));
        assertTrue(e.getMessage().contains("speech at 900.0 s"), e.getMessage());
    }

    @Test
    void speechBeforeTheFirstOrAfterTheLastSegmentIsRejected() {
        assertThrows(UnusableModelOutputException.class, () -> SegmentPlanValidator.validate(
                new SegmentPlan(List.of(seg(300, 3600, PROGRAM))), speech(3600, 10, 300)));
        assertThrows(UnusableModelOutputException.class, () -> SegmentPlanValidator.validate(
                new SegmentPlan(List.of(seg(0, 1800, PROGRAM))), speech(3600, 0, 2400)));
    }

    @Test
    void speechWithinRoundingOfTheNextSegmentIsAccepted() {
        List<PlannedSegment> result = SegmentPlanValidator.validate(
                new SegmentPlan(List.of(seg(0, 590, PROGRAM), seg(600, 3600, PROGRAM))),
                speech(3600, 0, 599.5)).segments();

        assertEquals(590, result.get(1).startSecond());
    }

    @Test
    void planWithoutSpeechIsOneProgramOverTheHour() {
        assertEquals(new SegmentPlan(List.of(new PlannedSegment(0, 3600, PROGRAM, true, true))),
                SegmentPlanValidator.withoutSpeech());
    }
}
