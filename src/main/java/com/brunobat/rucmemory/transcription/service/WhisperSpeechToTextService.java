package com.brunobat.rucmemory.transcription.service;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.resteasy.reactive.client.api.ClientMultipartForm;

import com.brunobat.rucmemory.broadcast.model.AudioFormat;
import com.brunobat.rucmemory.client.whisper.WhisperClient;
import com.brunobat.rucmemory.client.whisper.model.WhisperResponse;
import com.brunobat.rucmemory.config.RucConfig;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.model.TranscriptionException;

import io.quarkus.rest.client.reactive.QuarkusRestClientBuilder;

/**
 * Transcribes through a local Whisper HTTP service using segment-level timestamps.
 */
@ApplicationScoped
public class WhisperSpeechToTextService implements SpeechToTextService {

    private final String url;
    private final Optional<String> language;
    private final Optional<String> model;
    private final WhisperClient client;

    @Inject
    public WhisperSpeechToTextService(RucConfig config) {
        this(config.stt().url(), config.stt().language(), config.stt().model(), config.stt().timeout());
    }

    WhisperSpeechToTextService(String url, Optional<String> language, Optional<String> model, Duration timeout) {
        this.url = url;
        this.language = language.filter(l -> !l.isBlank());
        this.model = model.filter(m -> !m.isBlank());
        this.client = QuarkusRestClientBuilder.newBuilder()
                .baseUri(URI.create(url))
                .readTimeout(timeout.toMillis(), TimeUnit.MILLISECONDS)
                .build(WhisperClient.class);
    }

    @Override
    public Transcript transcribe(Path audioFile, AudioFormat format) throws TranscriptionException {
        ClientMultipartForm form = ClientMultipartForm.create()
                // the extension tells the server how to decode, since files named .wav may hold MP3 data
                .binaryFileUpload("file", uploadName(audioFile, format), audioFile.toString(), mediaType(format))
                .attribute("response_format", "verbose_json", null)
                .attribute("timestamp_granularities[]", "segment", null);
        language.ifPresent(l -> form.attribute("language", l, null));
        model.ifPresent(m -> form.attribute("model", m, null));

        WhisperResponse response;
        try {
            response = client.transcribe(form);
        } catch (RuntimeException e) {
            throw new TranscriptionException("Speech-to-text request to " + url + " (ruc.stt.url) failed for "
                    + audioFile.getFileName() + ": " + e.getMessage(), e);
        }
        if (response == null) {
            throw new TranscriptionException("Speech-to-text service at " + url + " returned no transcript");
        }
        List<TranscriptPiece> pieces = response.segments() == null ? List.of()
                : response.segments().stream()
                        .map(s -> new TranscriptPiece(s.start(), s.end(), s.text() == null ? "" : s.text().strip()))
                        .toList();
        return new Transcript(response.language(), pieces);
    }

    private static String uploadName(Path audioFile, AudioFormat format) {
        String name = audioFile.getFileName().toString();
        String base = name.contains(".") ? name.substring(0, name.lastIndexOf('.')) : name;
        return base + (format == AudioFormat.MP3 ? ".mp3" : ".wav");
    }

    private static String mediaType(AudioFormat format) {
        return format == AudioFormat.MP3 ? "audio/mpeg" : "audio/wav";
    }
}
