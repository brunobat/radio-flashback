package com.brunobat.rucmemory.pipeline;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.logging.Logger;

import com.brunobat.rucmemory.audio.AudioFormat;
import com.brunobat.rucmemory.audio.AudioFormatDetector;
import com.brunobat.rucmemory.ingest.DiscoveredFile;
import com.brunobat.rucmemory.state.FileState;
import com.brunobat.rucmemory.state.OutputLayout;
import com.brunobat.rucmemory.state.Stage;
import com.brunobat.rucmemory.state.StateStore;
import com.brunobat.rucmemory.state.Status;
import com.brunobat.rucmemory.state.Step;
import com.brunobat.rucmemory.stt.SpeechToTextService;
import com.brunobat.rucmemory.stt.Transcript;

/**
 * Moves one broadcast file through its stages, persisting each result before the next stage starts. A file
 * resumes at the first stage it has not completed; an error is recorded in its state and does not propagate.
 */
@ApplicationScoped
public class FileProcessor {

    static final String UNSUPPORTED_AUDIO = "unsupported or unreadable audio";

    private static final Logger LOG = Logger.getLogger(FileProcessor.class);

    @Inject
    StateStore store;

    @Inject
    AudioFormatDetector detector;

    @Inject
    SpeechToTextService speechToText;

    public FileOutcome process(DiscoveredFile file, OutputLayout layout) {
        Path dir = layout.fileDir(file);
        FileState state = store.readState(dir)
                .orElseGet(() -> FileState.pending(file.relativePath().toString(), file.name().fileName(),
                        Instant.now()));
        if (state.status() == Status.DONE) {
            return FileOutcome.alreadyDone();
        }
        state = state.started(Instant.now());
        store.writeState(dir, state);

        Step step = Step.TRANSCRIBE;
        try {
            if (state.stage() == Stage.PENDING) {
                state = transcribe(file, dir, state);
            }
            return FileOutcome.processed();
        } catch (Exception e) {
            String reason = e.getMessage() != null ? e.getMessage() : e.toString();
            LOG.warnf(e, "%s failed at %s", file.relativePath(), step);
            store.writeState(dir, state.failed(step, reason, Instant.now()));
            return FileOutcome.failed(reason);
        }
    }

    private FileState transcribe(DiscoveredFile file, Path dir, FileState state) throws Exception {
        AudioFormat format = detector.detect(file.path())
                .orElseThrow(() -> new UnusableInputException(UNSUPPORTED_AUDIO));
        state = state.withFormat(format, Instant.now());
        // a transcript written just before an interruption is reused rather than transcribed again
        Optional<Transcript> existing = store.readTranscript(dir);
        if (existing.isEmpty()) {
            store.writeTranscript(dir, speechToText.transcribe(file.path(), format));
        }
        state = state.completed(Stage.TRANSCRIBED, Instant.now());
        store.writeState(dir, state);
        return state;
    }

    static class UnusableInputException extends Exception {
        UnusableInputException(String message) {
            super(message);
        }
    }
}
