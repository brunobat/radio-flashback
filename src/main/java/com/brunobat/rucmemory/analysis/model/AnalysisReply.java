package com.brunobat.rucmemory.analysis.model;

import java.util.List;

/**
 * Program fields as returned by the analysis agent, before validation. The category is kept as text so that a value
 * outside the allowed ones is detected and rejected instead of being mapped silently.
 */
public record AnalysisReply(String programName, String author, List<String> guests, String soundTechnician,
        String category, String musicGenre, List<String> headlines, String summary, boolean discrepancy,
        String discrepancyDetails) {
}
