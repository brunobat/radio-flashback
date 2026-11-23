package com.brunobat.rucmemory.transcription.service;

import java.nio.file.Path;

import com.brunobat.rucmemory.ingestion.model.AudioFormat;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptionException;

/**
 * Turns one broadcast audio file into a time-coded transcript, keeping the language as spoken.
 * <p>
 * The default implementation calls a local Whisper HTTP service. Another engine can be used by providing a CDI
 * bean of this type annotated with {@code @Alternative} and {@code @Priority}.
 */
public interface SpeechToTextService {

    Transcript transcribe(Path audioFile, AudioFormat format) throws TranscriptionException;
}
