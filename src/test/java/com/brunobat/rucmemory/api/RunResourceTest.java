package com.brunobat.rucmemory.api;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;
import com.brunobat.rucmemory.ingestion.model.RunInProgressException;
import com.brunobat.rucmemory.ingestion.service.RunLockService;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.service.SpeechToTextService;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;
import io.restassured.path.json.JsonPath;

@QuarkusTest
@TestProfile(RunResourceTest.Roots.class)
class RunResourceTest {

    static final Path IN = Path.of("target/rest-runs/in");
    static final Path OUT = Path.of("target/rest-runs/out");

    public static class Roots implements QuarkusTestProfile {
        @Override
        public Map<String, String> getConfigOverrides() {
            return Map.of("ruc.input-root", IN.toString(), "ruc.output-root", OUT.toString());
        }
    }

    @InjectMock
    SpeechToTextService speechToText;

    @InjectMock
    SegmentationAgentService segmentation;

    @InjectMock
    AnalysisAgentService analysis;

    @Inject
    RunLockService runLock;

    @BeforeEach
    void oneGoodAndOneCorruptFile() throws Exception {
        RestTestSupport.recreate(IN);
        RestTestSupport.recreate(OUT);
        Files.write(IN.resolve("20040316230000.wav"), RestTestSupport.MP3);
        Files.writeString(IN.resolve("20040317000000.wav"), "not audio");
        Files.writeString(IN.resolve("notes.txt"), "x");
        when(speechToText.transcribe(any(), any()))
                .thenReturn(new Transcript("pt", List.of(new TranscriptPiece(0, 30, "Rock em Stock."))));
        when(segmentation.segment(any(), anyLong(), any()))
                .thenReturn(new SegmentPlan(List.of(new PlannedSegment(0, 3600, PROGRAM, true, true))));
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(new AnalysisReply("Rock em Stock", "Ana Lopes",
                List.of(), "", "MUSIC", "rock", List.of(), "", false, ""));
    }

    private static String startRun() {
        return given().post("/api/runs").then().statusCode(202)
                .body("status", equalTo("RUNNING")).body("runId", notNullValue())
                .extract().jsonPath().getString("runId");
    }

    @Test
    void runIsAcceptedAndCompletesWithCountsAndFailures() throws Exception {
        String runId = startRun();

        JsonPath status = RestTestSupport.awaitFinished(runId);

        assertEquals("COMPLETED", status.getString("status"));
        assertEquals(2, status.getInt("processed"));
        assertEquals(0, status.getInt("alreadyDone"));
        assertEquals(1, status.getInt("skippedInvalidName"));
        assertEquals(1, status.getInt("exportedRows"));
        assertEquals(List.of("20040317000000.wav"), status.getList("failed.file"));
        assertEquals(List.of("unsupported or unreadable audio"), status.getList("failed.reason"));
        assertTrue(Files.isRegularFile(OUT.resolve("csv/programs.csv")));
        given().get("/api/runs/latest").then().statusCode(200).body("runId", equalTo(runId));
    }

    @Test
    void secondRunIsRefusedWhileTheFirstIsRunning() throws Exception {
        CountDownLatch transcribing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        when(speechToText.transcribe(any(), any())).thenAnswer(call -> {
            transcribing.countDown();
            release.await(20, TimeUnit.SECONDS);
            return new Transcript("pt", List.of());
        });
        String runId = startRun();
        try {
            assertTrue(transcribing.await(20, TimeUnit.SECONDS), "run did not start transcribing");

            given().get("/api/runs/" + runId).then().statusCode(200).body("status", equalTo("RUNNING"))
                    .body("currentFile", equalTo("20040316230000.wav"));
            given().post("/api/runs").then().statusCode(409).body("error", containsString("in progress"));
            // what a batch ingest started meanwhile would meet
            assertThrows(RunInProgressException.class, () -> runLock.acquire(OUT));
        } finally {
            release.countDown();
        }
        assertEquals("COMPLETED", RestTestSupport.awaitFinished(runId).getString("status"));
        // the lock is free again as soon as the run is reported finished
        assertEquals("COMPLETED", RestTestSupport.awaitFinished(startRun()).getString("status"));
    }

    @Test
    void unusableInputRootFailsTheRun() throws Exception {
        RestTestSupport.recreate(IN);
        Files.delete(IN);

        JsonPath status = RestTestSupport.awaitFinished(startRun());

        assertEquals("FAILED", status.getString("status"));
        assertTrue(status.getString("error").contains("Input root is not a directory"), status.getString("error"));
    }

    @Test
    void unknownRunIsNotFound() {
        given().get("/api/runs/does-not-exist").then().statusCode(404).body("error", containsString("Unknown run"));
    }

}
