package com.brunobat.rucmemory.run.service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import com.brunobat.rucmemory.broadcast.model.DiscoveredFile;
import com.brunobat.rucmemory.broadcast.model.DiscoveryResult;
import com.brunobat.rucmemory.broadcast.service.FileDiscoveryService;
import com.brunobat.rucmemory.catalog.service.CsvExportService;
import com.brunobat.rucmemory.processing.model.FileOutcome;
import com.brunobat.rucmemory.processing.model.OutputLayout;
import com.brunobat.rucmemory.processing.service.FileProcessingService;
import com.brunobat.rucmemory.run.model.InvalidRunRequestException;
import com.brunobat.rucmemory.run.model.RunProgress;
import com.brunobat.rucmemory.run.model.RunResult;

/**
 * Runs ingestion over an input tree, strictly one broadcast file at a time.
 */
@ApplicationScoped
public class RunService {

    @Inject
    FileDiscoveryService fileDiscovery;

    @Inject
    FileProcessingService fileProcessing;

    @Inject
    CsvExportService csvExport;

    @Inject
    RunLockService runLock;

    /**
     * Processes every broadcast file under {@code inputRoot}, then regenerates the CSVs.
     *
     * @throws InvalidRunRequestException when the input root is unusable
     * @throws com.brunobat.rucmemory.run.model.RunInProgressException when another run holds the output root
     */
    public RunResult run(Path inputRoot, Path outputRoot) {
        validate(inputRoot);
        try (RunLockService.Lock lock = runLock.acquire(outputRoot)) {
            return runHoldingLock(inputRoot, outputRoot, RunProgress.NONE);
        }
    }

    /**
     * Same as {@link #run(Path, Path)} for a caller that already holds the output root's lock and releases it after,
     * reporting each step to {@code progress}.
     */
    public RunResult runHoldingLock(Path inputRoot, Path outputRoot, RunProgress progress) {
        validate(inputRoot);
        OutputLayout layout = new OutputLayout(outputRoot);
        DiscoveryResult discovered = fileDiscovery.discover(inputRoot, outputRoot);
        progress.discovered(discovered);
        int processed = 0;
        int alreadyDone = 0;
        List<RunResult.FailedFile> failed = new ArrayList<>();
        for (DiscoveredFile file : discovered.broadcastFiles()) {
            progress.fileStarted(file.relativePath());
            FileOutcome outcome = process(file, layout);
            progress.fileFinished(file.relativePath(), outcome);
            switch (outcome.kind()) {
                case ALREADY_DONE -> alreadyDone++;
                case PROCESSED -> processed++;
                case FAILED -> {
                    processed++;
                    failed.add(new RunResult.FailedFile(file.relativePath(), outcome.failureReason()));
                }
            }
        }
        // regenerated from everything analysed so far, including files finished by earlier runs
        int exported = csvExport.export(layout);
        return new RunResult(processed, alreadyDone, discovered.skipped(), List.copyOf(failed), exported,
                layout.csvDir());
    }

    /** Checked before taking the lock, so a mistyped input never creates or locks an output folder. */
    public void validate(Path inputRoot) {
        if (!Files.isDirectory(inputRoot)) {
            throw new InvalidRunRequestException("Input root is not a directory: " + inputRoot);
        }
        if (!Files.isReadable(inputRoot) || !Files.isExecutable(inputRoot)) {
            throw new InvalidRunRequestException("Input root is not readable: " + inputRoot);
        }
    }

    private FileOutcome process(DiscoveredFile file, OutputLayout layout) {
        try {
            return fileProcessing.process(file, layout);
        } catch (RuntimeException e) {
            // e.g. the state itself cannot be written; the file is reported and the run moves on
            return FileOutcome.failed(e.getMessage() != null ? e.getMessage() : e.toString());
        }
    }
}
