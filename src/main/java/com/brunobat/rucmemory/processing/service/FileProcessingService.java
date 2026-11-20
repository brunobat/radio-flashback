package com.brunobat.rucmemory.processing.service;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.logging.Logger;

import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.LlmRetry;
import com.brunobat.rucmemory.analysis.service.SegmentPlanValidator;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;
import com.brunobat.rucmemory.analysis.service.TranscriptFormatter;
import com.brunobat.rucmemory.broadcast.model.AudioFormat;
import com.brunobat.rucmemory.broadcast.model.DiscoveredFile;
import com.brunobat.rucmemory.broadcast.service.AudioFormatDetectionService;
import com.brunobat.rucmemory.config.RucConfig;
import com.brunobat.rucmemory.processing.model.FileOutcome;
import com.brunobat.rucmemory.processing.model.FileState;
import com.brunobat.rucmemory.processing.model.OutputLayout;
import com.brunobat.rucmemory.processing.model.Stage;
import com.brunobat.rucmemory.processing.model.Status;
import com.brunobat.rucmemory.processing.model.Step;
import com.brunobat.rucmemory.processing.repository.FileStateRepository;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.service.SpeechToTextService;

/**
 * Moves one broadcast file through its stages, persisting each result before the next stage starts. A file
 * resumes at the first stage it has not completed; an error is recorded in its state and does not propagate.
 */
@ApplicationScoped
public class FileProcessingService {

    static final String UNSUPPORTED_AUDIO = "unsupported or unreadable audio";

    private static final Logger LOG = Logger.getLogger(FileProcessingService.class);

    @Inject
    FileStateRepository repository;

    @Inject
    AudioFormatDetectionService formatDetection;

    @Inject
    SpeechToTextService speechToText;

    @Inject
    SegmentationAgentService segmentation;

    @Inject
    RucConfig config;

    public FileOutcome process(DiscoveredFile file, OutputLayout layout) {
        Path dir = layout.fileDir(file);
        FileState state = repository.readState(dir)
                .orElseGet(() -> FileState.pending(file.relativePath().toString(), file.name().fileName(),
                        Instant.now()));
        if (state.status() == Status.DONE) {
            return FileOutcome.alreadyDone();
        }
        state = state.started(Instant.now());
        repository.writeState(dir, state);

        Step step = Step.TRANSCRIBE;
        try {
            if (state.stage() == Stage.PENDING) {
                state = transcribe(file, dir, state);
            }
            step = Step.SEGMENT;
            if (state.stage() == Stage.TRANSCRIBED) {
                state = segment(file, dir, state);
            }
            return FileOutcome.processed();
        } catch (Exception e) {
            String reason = e.getMessage() != null ? e.getMessage() : e.toString();
            LOG.warnf(e, "%s failed at %s", file.relativePath(), step);
            repository.writeState(dir, state.failed(step, reason, Instant.now()));
            return FileOutcome.failed(reason);
        }
    }

    private FileState transcribe(DiscoveredFile file, Path dir, FileState state) throws Exception {
        AudioFormat format = formatDetection.detect(file.path())
                .orElseThrow(() -> new UnusableInputException(UNSUPPORTED_AUDIO));
        state = state.withFormat(format, Instant.now());
        // a transcript written just before an interruption is reused rather than transcribed again
        Optional<Transcript> existing = repository.readTranscript(dir);
        if (existing.isEmpty()) {
            repository.writeTranscript(dir, speechToText.transcribe(file.path(), format));
        }
        state = state.completed(Stage.TRANSCRIBED, Instant.now());
        repository.writeState(dir, state);
        return state;
    }

    private FileState segment(DiscoveredFile file, Path dir, FileState state) {
        Transcript transcript = repository.readTranscript(dir)
                .orElseThrow(() -> new IllegalStateException("transcript.json is missing"));
        // a plan written just before an interruption is reused rather than requested again
        if (repository.readSegments(dir).isEmpty()) {
            repository.writeSegments(dir, plan(file, transcript));
        }
        state = state.completed(Stage.SEGMENTED, Instant.now());
        repository.writeState(dir, state);
        return state;
    }

    private SegmentPlan plan(DiscoveredFile file, Transcript transcript) {
        if (!hasSpeech(transcript)) {
            return SegmentPlanValidator.withoutSpeech();
        }
        long duration = TranscriptFormatter.durationSeconds(transcript);
        String text = TranscriptFormatter.timeCoded(transcript.pieces());
        return LlmRetry.call(config.llm().maxRetries(), "segmentation",
                () -> SegmentPlanValidator.validate(segmentation.segment(file.name().fileName(), duration, text),
                        duration));
    }

    static boolean hasSpeech(Transcript transcript) {
        return transcript.pieces().stream().anyMatch(p -> p.text() != null && !p.text().isBlank());
    }

    static class UnusableInputException extends Exception {
        UnusableInputException(String message) {
            super(message);
        }
    }
}
