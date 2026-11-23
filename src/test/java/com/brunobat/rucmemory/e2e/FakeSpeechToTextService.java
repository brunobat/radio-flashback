package com.brunobat.rucmemory.e2e;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Alternative;

import com.brunobat.rucmemory.broadcast.model.AudioFormat;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.model.TranscriptionException;
import com.brunobat.rucmemory.transcription.service.SpeechToTextService;

/**
 * Canned transcripts for the fixture tree. Enabled as a CDI alternative by {@link EndToEndProfile}: replacing the
 * speech-to-text implementation needs nothing outside this bean.
 */
@Alternative
@ApplicationScoped
public class FakeSpeechToTextService implements SpeechToTextService {

    static final Map<String, Transcript> BY_FILE = Map.of(
            "20040316230000.wav", new Transcript("pt", List.of(
                    new TranscriptPiece(0, 40, "Publicidade. RUC, Rádio Universidade de Coimbra."),
                    new TranscriptPiece(60, 3590, "Rock em Stock com Ana Lopes, hoje com Pedro Gomes e Maria Reis."))),
            "20040317000000.wav", new Transcript("pt", List.of(
                    new TranscriptPiece(0, 1700, "Continua o Rock em Stock, com Ana Lopes."),
                    new TranscriptPiece(1800, 1850, "Jingle. RUC."),
                    new TranscriptPiece(1860, 3590, "Noticiário RUC. São agora 2 da manhã. Greve na universidade."))));

    @Override
    public Transcript transcribe(Path audioFile, AudioFormat format) throws TranscriptionException {
        Transcript transcript = BY_FILE.get(audioFile.getFileName().toString());
        if (transcript == null) {
            throw new TranscriptionException("no canned transcript for " + audioFile.getFileName());
        }
        return transcript;
    }
}
