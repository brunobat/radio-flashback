package com.brunobat.rucmemory.e2e;

import java.util.List;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;

/**
 * Canned analyses for the fixture tree, keyed by the segment start the application passes in.
 */
@Alternative
@ApplicationScoped
public class FakeAnalysisAgentService implements AnalysisAgentService {

    private static final AnalysisReply ROCK_EM_STOCK = new AnalysisReply("Rock em Stock", "Ana Lopes",
            List.of("Pedro Gomes e Maria Reis"), "", "MUSIC", "rock", List.of(), "", false, "");

    static final Map<String, AnalysisReply> BY_SEGMENT_START = Map.of(
            "2004-03-16T23:01:00+00:00", ROCK_EM_STOCK,
            "2004-03-17T00:00:00+00:00", new AnalysisReply("rock em stock", "Ana Lopes", List.of("Rui Costa"), "",
                    "MUSIC", "", List.of(), "", false, ""),
            "2004-03-17T00:31:00+00:00", new AnalysisReply("Noticiário RUC", "", List.of(), "", "NEWS", "",
                    List.of("Greve na universidade", "Eleições académicas"),
                    "A greve na universidade continua. As eleições académicas são amanhã.", true,
                    "O locutor diz 02:00; o ficheiro indica 00:31."));

    @Override
    public AnalysisReply analyse(String fileName, String segmentStart, String segmentEnd, String transcript) {
        AnalysisReply reply = BY_SEGMENT_START.get(segmentStart);
        if (reply == null) {
            throw new IllegalStateException("no canned analysis for " + fileName + " at " + segmentStart);
        }
        return reply;
    }
}
