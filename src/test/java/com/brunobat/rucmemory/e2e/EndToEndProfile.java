package com.brunobat.rucmemory.e2e;

import java.util.Set;

import io.quarkus.test.junit.QuarkusTestProfile;

/** Replaces speech-to-text and both agents with their canned fakes. */
public class EndToEndProfile implements QuarkusTestProfile {

    @Override
    public Set<Class<?>> getEnabledAlternatives() {
        return Set.of(FakeSpeechToTextService.class, FakeSegmentationAgentService.class,
                FakeAnalysisAgentService.class);
    }
}
