package com.brunobat.rucmemory.transcription.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.ingestion.model.AudioFormat;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.model.TranscriptionException;
import com.sun.net.httpserver.HttpServer;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class WhisperSpeechToTextServiceTest {

    private static final String VERBOSE_JSON = """
            {"task":"transcribe","language":"pt","duration":9.5,"text":"...",
             "segments":[{"id":0,"start":0.0,"end":4.5,"text":" Rádio Universidade de Coimbra."},
                         {"id":1,"start":4.5,"end":9.5,"text":" São agora meia-noite.","avg_logprob":-0.2}]}
            """;

    @TempDir
    Path dir;

    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    private String startStub(AtomicReference<String> requestBody) throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/v1/audio/transcriptions", exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.ISO_8859_1));
            byte[] body = VERBOSE_JSON.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return "http://localhost:" + server.getAddress().getPort();
    }

    @Test
    void mapsVerboseJsonSegmentsToTranscript() throws Exception {
        AtomicReference<String> request = new AtomicReference<>();
        String url = startStub(request);
        Path audio = Files.write(dir.resolve("20040316000011.wav"), new byte[] { 'I', 'D', '3', 4, 0 });
        var service = new WhisperSpeechToTextService(url, Optional.of("pt"), Optional.empty(), Duration.ofSeconds(10));

        Transcript transcript = service.transcribe(audio, AudioFormat.MP3);

        assertEquals(new Transcript("pt", List.of(
                new TranscriptPiece(0.0, 4.5, "Rádio Universidade de Coimbra."),
                new TranscriptPiece(4.5, 9.5, "São agora meia-noite."))), transcript);
        String body = request.get();
        assertTrue(body.contains("filename=\"20040316000011.mp3\""), body);
        assertTrue(body.contains("verbose_json"), body);
        assertTrue(body.contains("name=\"language\""), body);
        assertTrue(body.contains("timestamp_granularities[]"), body);
    }

    @Test
    void unreachableServiceNamesTheConfiguredUrl() throws Exception {
        int freePort;
        try (ServerSocket socket = new ServerSocket(0)) {
            freePort = socket.getLocalPort();
        }
        String url = "http://localhost:" + freePort;
        Path audio = Files.write(dir.resolve("20040316000011.wav"), new byte[] { 'I', 'D', '3', 4, 0 });
        var service = new WhisperSpeechToTextService(url, Optional.empty(), Optional.empty(), Duration.ofSeconds(5));

        TranscriptionException e = assertThrows(TranscriptionException.class,
                () -> service.transcribe(audio, AudioFormat.MP3));

        assertTrue(e.getMessage().contains(url), e.getMessage());
    }
}
