package com.brunobat.rucmemory.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.Duration;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class RucConfigTest {

    @Inject
    RucConfig config;

    @Test
    void defaultsAreLoaded() {
        assertTrue(config.inputRoot().isEmpty());
        assertEquals(Path.of("./ruc-output"), config.outputRoot());
        assertEquals(Duration.ofMinutes(5), config.boundaryTolerance());
        assertEquals(2, config.llm().maxRetries());
        assertEquals("http://localhost:9000", config.stt().url());
        assertEquals("pt", config.stt().language().orElseThrow());
        assertEquals(Duration.ofMinutes(30), config.stt().timeout());
    }
}
