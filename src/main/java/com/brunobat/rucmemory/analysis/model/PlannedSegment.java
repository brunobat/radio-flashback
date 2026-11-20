package com.brunobat.rucmemory.analysis.model;

/**
 * One segment of an hour file, with offsets in seconds from the start of the file.
 *
 * @param startSecond where the segment starts
 * @param endSecond where the segment ends
 * @param blockType whether it is a program or a station break
 * @param touchesStart whether the segment begins at the very start of the file, possibly cut by the hour boundary
 * @param touchesEnd whether the segment runs to the very end of the file, possibly cut by the hour boundary
 */
public record PlannedSegment(double startSecond, double endSecond, BlockType blockType, boolean touchesStart,
        boolean touchesEnd) {
}
