package com.brunobat.rucmemory.ingestion.model;

public enum RunStatus {
    RUNNING,
    /** finished, even if some files failed; those are listed in the status */
    COMPLETED,
    /** could not run at all, for example because the input root is missing */
    FAILED
}
