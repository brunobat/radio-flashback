package com.brunobat.rucmemory.ingestion.service;

import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.enterprise.context.ApplicationScoped;

import com.brunobat.rucmemory.api.RunStatusDto.FailedFileDto;
import com.brunobat.rucmemory.api.RunStatusDto;
import com.brunobat.rucmemory.ingestion.model.DiscoveryResult;
import com.brunobat.rucmemory.ingestion.model.FileOutcome;
import com.brunobat.rucmemory.ingestion.model.RunProgress;
import com.brunobat.rucmemory.ingestion.model.RunResult;
import com.brunobat.rucmemory.ingestion.model.RunStatus;

/**
 * Keeps the status of the runs started by this server process, in memory.
 */
@ApplicationScoped
public class RunRegistryService {

    private final Map<String, Tracker> runs = new ConcurrentHashMap<>();
    private volatile Tracker latest;

    public Tracker start() {
        Tracker tracker = new Tracker(UUID.randomUUID().toString(), Instant.now());
        runs.put(tracker.runId, tracker);
        latest = tracker;
        return tracker;
    }

    public Optional<RunStatusDto> status(String runId) {
        return Optional.ofNullable(runs.get(runId)).map(Tracker::snapshot);
    }

    public Optional<RunStatusDto> latest() {
        return Optional.ofNullable(latest).map(Tracker::snapshot);
    }

    /** Follows one run; every method may be called from the run's thread while requests read snapshots. */
    public static final class Tracker implements RunProgress {

        private final String runId;
        private final Instant startedAt;
        private RunStatus status = RunStatus.RUNNING;
        private Instant finishedAt;
        private String currentFile;
        private int processed;
        private int alreadyDone;
        private long skippedInvalidName;
        private long skippedOther;
        private final List<FailedFileDto> failed = new ArrayList<>();
        private Integer exportedRows;
        private String error;

        Tracker(String runId, Instant startedAt) {
            this.runId = runId;
            this.startedAt = startedAt;
        }

        public String runId() {
            return runId;
        }

        @Override
        public synchronized void discovered(DiscoveryResult result) {
            skippedInvalidName = result.skipped().stream()
                    .filter(s -> DiscoveryResult.INVALID_NAME.equals(s.reason())).count();
            skippedOther = result.skipped().size() - skippedInvalidName;
        }

        @Override
        public synchronized void fileStarted(Path relativePath) {
            currentFile = relativePath.toString();
        }

        @Override
        public synchronized void fileFinished(Path relativePath, FileOutcome outcome) {
            currentFile = null;
            switch (outcome.kind()) {
                case ALREADY_DONE -> alreadyDone++;
                case PROCESSED -> processed++;
                case FAILED -> {
                    processed++;
                    failed.add(new FailedFileDto(relativePath.toString(), outcome.failureReason()));
                }
            }
        }

        public synchronized void completed(RunResult result) {
            processed = result.processed();
            alreadyDone = result.alreadyDone();
            skippedInvalidName = result.skippedInvalidName();
            skippedOther = result.skippedOther();
            failed.clear();
            result.failed().forEach(f -> failed.add(new FailedFileDto(f.relativePath().toString(), f.reason())));
            exportedRows = result.exportedRows();
            finish(RunStatus.COMPLETED);
        }

        public synchronized void failed(String message) {
            error = message;
            finish(RunStatus.FAILED);
        }

        private void finish(RunStatus outcome) {
            currentFile = null;
            finishedAt = Instant.now();
            status = outcome;
        }

        synchronized RunStatusDto snapshot() {
            return new RunStatusDto(runId, status, startedAt, finishedAt, currentFile, processed, alreadyDone,
                    skippedInvalidName, skippedOther, List.copyOf(failed), exportedRows, error);
        }
    }
}
