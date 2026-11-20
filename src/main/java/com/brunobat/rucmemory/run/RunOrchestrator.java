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
import com.brunobat.rucmemory.pipeline.FileOutcome;
import com.brunobat.rucmemory.pipeline.FileProcessor;
import com.brunobat.rucmemory.state.OutputLayout;

/**
 * Runs ingestion over an input tree, strictly one broadcast file at a time.
 */
@ApplicationScoped
public class RunOrchestrator {

    @Inject
    FileDiscovery discovery;

    @Inject
    FileProcessor processor;

    public RunResult run(Path inputRoot, Path outputRoot) {
        if (!Files.isDirectory(inputRoot)) {
            throw new InvalidRunRequestException("Input root is not a directory: " + inputRoot);
        }
        if (!Files.isReadable(inputRoot) || !Files.isExecutable(inputRoot)) {
            throw new InvalidRunRequestException("Input root is not readable: " + inputRoot);
        }
        OutputLayout layout = new OutputLayout(outputRoot);
        DiscoveryResult discovered = discovery.discover(inputRoot, outputRoot);
        int processed = 0;
        int alreadyDone = 0;
        List<RunResult.FailedFile> failed = new ArrayList<>();
        for (DiscoveredFile file : discovered.broadcastFiles()) {
            FileOutcome outcome = process(file, layout);
            switch (outcome.kind()) {
                case ALREADY_DONE -> alreadyDone++;
                case PROCESSED -> processed++;
                case FAILED -> {
                    processed++;
                    failed.add(new RunResult.FailedFile(file.relativePath(), outcome.failureReason()));
                }
            }
        }
        return new RunResult(processed, alreadyDone, discovered.skipped(), List.copyOf(failed));
    }

    private FileOutcome process(DiscoveredFile file, OutputLayout layout) {
        try {
            return processor.process(file, layout);
        } catch (RuntimeException e) {
            // e.g. the state itself cannot be written; the file is reported and the run moves on
            return FileOutcome.failed(e.getMessage() != null ? e.getMessage() : e.toString());
        }
    }
}
