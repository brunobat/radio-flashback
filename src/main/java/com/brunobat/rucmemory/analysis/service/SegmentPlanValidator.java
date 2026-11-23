package com.brunobat.rucmemory.analysis.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.brunobat.rucmemory.analysis.model.BlockType;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.model.UnusableModelOutputException;
import com.brunobat.rucmemory.transcription.model.Transcript;

/**
 * Checks a segment plan returned by the model and makes it contiguous. Overlaps from rounding are closed, and so are
 * gaps in which nobody speaks (silence or untranscribed music, which then belongs to the following segment). A gap in
 * which speech starts would hand that speech to the wrong segment, so such a plan, like anything else that cannot be
 * a valid split of the hour, is rejected as unusable and the model is asked again.
 */
public final class SegmentPlanValidator {

    /** Length assumed for a file whose transcript is empty. */
    public static final double HOUR_SECONDS = 3600;

    /**
     * Largest overlap between neighbours, and largest distance between speech and the segment the model meant it for,
     * that is treated as rounding rather than as a wrong plan.
     */
    static final double OVERLAP_TOLERANCE_SECONDS = 1.0;

    private SegmentPlanValidator() {
    }

    /**
     * @param transcript the transcript the plan was made from; the last segment is extended to the end of it
     * @return the plan sorted, contiguous from 0, with the touch flags set on the first and last segment only
     */
    public static SegmentPlan validate(SegmentPlan plan, Transcript transcript) {
        double duration = TranscriptFormatter.durationSeconds(transcript);
        if (plan == null || plan.segments().isEmpty()) {
            throw new UnusableModelOutputException("segmentation returned no segments");
        }
        for (PlannedSegment s : plan.segments()) {
            if (s == null || s.blockType() == null) {
                throw new UnusableModelOutputException("segment without a block type");
            }
            if (s.startSecond() < 0 || s.endSecond() <= s.startSecond()) {
                throw new UnusableModelOutputException(
                        "segment with invalid bounds " + s.startSecond() + "-" + s.endSecond());
            }
        }
        List<PlannedSegment> sorted = plan.segments().stream()
                .sorted(Comparator.comparingDouble(PlannedSegment::startSecond)).toList();
        List<PlannedSegment> result = new ArrayList<>();
        double previousEnd = 0;
        for (int i = 0; i < sorted.size(); i++) {
            PlannedSegment s = sorted.get(i);
            if (s.startSecond() < previousEnd - OVERLAP_TOLERANCE_SECONDS) {
                throw new UnusableModelOutputException("segments overlap at " + s.startSecond() + " (previous ends at "
                        + previousEnd + ")");
            }
            requireNoSpeech(transcript, previousEnd, s.startSecond() - OVERLAP_TOLERANCE_SECONDS);
            boolean last = i == sorted.size() - 1;
            if (last) {
                requireNoSpeech(transcript, s.endSecond() + OVERLAP_TOLERANCE_SECONDS, Double.MAX_VALUE);
            }
            double end = last ? Math.max(s.endSecond(), duration) : s.endSecond();
            if (end <= previousEnd) {
                throw new UnusableModelOutputException("segment ending at " + s.endSecond() + " lies inside another");
            }
            result.add(new PlannedSegment(previousEnd, end, s.blockType(), i == 0, last));
            previousEnd = end;
        }
        return new SegmentPlan(result);
    }

    /** Rejects the plan when speech starts in {@code [from, to)}, a stretch no segment of the plan covers. */
    private static void requireNoSpeech(Transcript transcript, double from, double to) {
        transcript.pieces().stream()
                .filter(p -> p.text() != null && !p.text().isBlank())
                .filter(p -> p.startSecond() >= from && p.startSecond() < to)
                .findFirst()
                .ifPresent(p -> {
                    throw new UnusableModelOutputException("speech at " + p.startSecond()
                            + " s is not covered by any segment");
                });
    }

    /** The plan used without asking the model when nothing was said: one program over the whole hour. */
    public static SegmentPlan withoutSpeech() {
        return new SegmentPlan(List.of(new PlannedSegment(0, HOUR_SECONDS, BlockType.PROGRAM, true, true)));
    }
}
