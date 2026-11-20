package com.brunobat.rucmemory.run;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import com.brunobat.rucmemory.ingest.DiscoveredFile;
import com.brunobat.rucmemory.ingest.DiscoveryResult;
import com.brunobat.rucmemory.ingest.FileDiscovery;

/**
 * Runs ingestion over an input tree, strictly one broadcast file at a time.
 */
@ApplicationScoped
public class RunOrchestrator {

    @Inject
    FileDiscovery discovery;

    public RunResult run(Path inputRoot, Path outputRoot) {
        if (!Files.isDirectory(inputRoot)) {
            throw new InvalidRunRequestException("Input root is not a directory: " + inputRoot);
        }
        if (!Files.isReadable(inputRoot) || !Files.isExecutable(inputRoot)) {
            throw new InvalidRunRequestException("Input root is not readable: " + inputRoot);
        }
        DiscoveryResult discovered = discovery.discover(inputRoot);
        int processed = 0;
        List<RunResult.FailedFile> failed = new ArrayList<>();
        for (DiscoveredFile file : discovered.broadcastFiles()) {
            process(file, outputRoot);
            processed++;
        }
        return new RunResult(processed, 0, discovered.skipped(), List.copyOf(failed));
    }

    private void process(DiscoveredFile file, Path outputRoot) {
        // per-file pipeline stages are added here
    }
}
