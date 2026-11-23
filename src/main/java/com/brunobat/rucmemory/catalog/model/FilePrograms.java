package com.brunobat.rucmemory.catalog.model;

import java.util.List;

import com.brunobat.rucmemory.ingestion.model.BroadcastFileName;

/**
 * The catalogue rows of one analysed hour file, in segment order, with what is known about its edges.
 *
 * @param firstTouchesStart whether the first segment starts at the very beginning of the file
 * @param lastTouchesEnd whether the last segment runs to the very end of the file
 */
public record FilePrograms(BroadcastFileName name, List<ProgramRecord> records, boolean firstTouchesStart,
        boolean lastTouchesEnd) {

    public FilePrograms {
        if (records.isEmpty()) {
            throw new IllegalArgumentException("a file has at least one segment: " + name.fileName());
        }
        records = List.copyOf(records);
    }
}
