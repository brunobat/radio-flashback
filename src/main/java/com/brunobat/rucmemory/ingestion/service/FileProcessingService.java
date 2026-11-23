package com.brunobat.rucmemory.ingestion.service;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.logging.Logger;

import com.brunobat.rucmemory.analysis.model.BlockType;
import com.brunobat.rucmemory.analysis.model.FileAnalysis;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentAnalysis;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;
import com.brunobat.rucmemory.analysis.service.AnalysisNormalizer;
import com.brunobat.rucmemory.analysis.service.LlmRetry;
import com.brunobat.rucmemory.analysis.service.SegmentPlanValidator;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;
import com.brunobat.rucmemory.analysis.service.TranscriptFormatter;
import com.brunobat.rucmemory.config.RucConfig;
import com.brunobat.rucmemory.ingestion.model.AudioFormat;
import com.brunobat.rucmemory.ingestion.model.BroadcastFileName;
import com.brunobat.rucmemory.ingestion.model.DiscoveredFile;
import com.brunobat.rucmemory.ingestion.model.FileOutcome;
import com.brunobat.rucmemory.ingestion.model.FileState;
import com.brunobat.rucmemory.ingestion.model.OutputLayout;
import com.brunobat.rucmemory.ingestion.model.Stage;
import com.brunobat.rucmemory.ingestion.model.Status;
import com.brunobat.rucmemory.ingestion.model.Step;
import com.brunobat.rucmemory.ingestion.repository.FileStateRepository;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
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
    AnalysisAgentService analysis;

    @Inject
    RucConfig config;

    public FileOutcome process(DiscoveredFile file, OutputLayout layout) {
        Path dir = layout.fileDir(file);
        FileState state = repository.readState(dir)
                .orElseGet(() -> FileState.pending(file.relativePath().toString(), file.name().fileName(),
                        Instant.now()));
        state = reconcile(file, dir, state);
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
            step = Step.ANALYSE;
            if (state.stage() == Stage.SEGMENTED) {
                state = analyse(file, dir, state);
            }
            return FileOutcome.processed();
        } catch (Exception e) {
            String reason = e.getMessage() != null ? e.getMessage() : e.toString();
            LOG.warnf(e, "%s failed at %s", file.relativePath(), step);
            repository.writeState(dir, state.failed(step, reason, Instant.now()));
            return FileOutcome.failed(reason);
        }
    }

    /**
     * Steps the file back when outputs of stages it has completed were removed, for example deleted by hand to have
     * the segmentation and analysis redone. Outputs built on a removed one are removed too, since they no longer
     * match it.
     */
    private FileState reconcile(DiscoveredFile file, Path dir, FileState state) {
        Stage supported = supportedStage(dir, state.stage());
        if (supported == state.stage()) {
            return state;
        }
        if (supported.compareTo(Stage.TRANSCRIBED) < 0) {
            repository.deleteSegments(dir);
        }
        if (supported.compareTo(Stage.SEGMENTED) < 0) {
            repository.deleteAnalysis(dir);
        }
        LOG.infof("%s: outputs after stage %s are missing and will be redone", file.relativePath(), supported);
        FileState reopened = state.reopened(supported, Instant.now());
        repository.writeState(dir, reopened);
        return reopened;
    }

    /** The last stage, up to the recorded one, whose outputs are all on disk. */
    private Stage supportedStage(Path dir, Stage recorded) {
        if (recorded == Stage.PENDING || !repository.hasTranscript(dir)) {
            return Stage.PENDING;
        }
        if (recorded == Stage.TRANSCRIBED) {
            return Stage.TRANSCRIBED;
        }
        Optional<SegmentPlan> plan = repository.readSegments(dir);
        if (plan.isEmpty()) {
            return Stage.TRANSCRIBED;
        }
        if (recorded == Stage.SEGMENTED) {
            return Stage.SEGMENTED;
        }
        int analysed = repository.readAnalysis(dir).map(a -> a.segments().size()).orElse(0);
        return analysed >= plan.get().segments().size() ? Stage.ANALYZED : Stage.SEGMENTED;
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
                        transcript));
    }

    private FileState analyse(DiscoveredFile file, Path dir, FileState state) {
        Transcript transcript = repository.readTranscript(dir)
                .orElseThrow(() -> new IllegalStateException("transcript.json is missing"));
        List<PlannedSegment> segments = repository.readSegments(dir)
                .orElseThrow(() -> new IllegalStateException("segments.json is missing")).segments();
        // segments analysed by an earlier attempt are kept; work continues with the first one missing
        FileAnalysis done = repository.readAnalysis(dir).orElseGet(() -> new FileAnalysis(List.of()));
        for (int i = done.segments().size(); i < segments.size(); i++) {
            done = done.plus(analyse(file, transcript, segments.get(i), i == segments.size() - 1));
            repository.writeAnalysis(dir, done);
        }
        state = state.completed(Stage.ANALYZED, Instant.now());
        repository.writeState(dir, state);
        return state;
    }

    private SegmentAnalysis analyse(DiscoveredFile file, Transcript transcript, PlannedSegment segment,
            boolean last) {
        if (segment.blockType() == BlockType.STATION_BREAK) {
            return SegmentAnalysis.stationBreak();
        }
        List<TranscriptPiece> pieces = TranscriptFormatter.slice(transcript, segment.startSecond(),
                segment.endSecond(), last);
        if (!hasSpeech(new Transcript(transcript.language(), pieces))) {
            return SegmentAnalysis.musicWithoutSpeech();
        }
        BroadcastFileName name = file.name();
        String start = BroadcastFileName.format(name.at(segment.startSecond()));
        String end = BroadcastFileName.format(name.at(segment.endSecond()));
        String text = TranscriptFormatter.clockTimed(pieces, name);
        return LlmRetry.call(config.llm().maxRetries(), "analysis of segment at " + start,
                () -> AnalysisNormalizer.normalize(analysis.analyse(name.fileName(), start, end, text)));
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
