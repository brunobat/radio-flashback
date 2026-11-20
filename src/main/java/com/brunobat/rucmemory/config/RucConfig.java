package com.brunobat.rucmemory.config;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/**
 * Application settings for ingesting Radio Universidade de Coimbra broadcast files.
 */
@ConfigMapping(prefix = "ruc")
public interface RucConfig {

    /**
     * Root of the folder tree holding the hourly broadcast files. Required to start a run.
     */
    Optional<Path> inputRoot();

    /**
     * Folder receiving per-file state, transcripts and the CSV export.
     */
    @WithDefault("./ruc-output")
    Path outputRoot();

    /**
     * Allowed deviation from one hour between two files for them to count as consecutive.
     */
    @WithDefault("PT5M")
    Duration boundaryTolerance();

    Llm llm();

    Stt stt();

    interface Llm {
        /**
         * How many times an unusable model answer is retried before the file is marked as failed.
         */
        @WithDefault("2")
        int maxRetries();
    }

    interface Stt {
        /**
         * Base URL of the local Whisper HTTP service.
         */
        @WithDefault("http://localhost:9000")
        String url();

        /**
         * Language hint passed to speech-to-text; empty means auto-detect.
         */
        @WithDefault("pt")
        Optional<String> language();

        /**
         * Model name sent to the Whisper service; servers that load a single model ignore it.
         */
        Optional<String> model();

        /**
         * Maximum time allowed to transcribe a single file.
         */
        @WithDefault("PT30M")
        Duration timeout();
    }
}
