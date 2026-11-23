package com.brunobat.rucmemory.api;

import static com.brunobat.rucmemory.analysis.model.BlockType.PROGRAM;
import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.brunobat.rucmemory.analysis.model.AnalysisReply;
import com.brunobat.rucmemory.analysis.model.PlannedSegment;
import com.brunobat.rucmemory.analysis.model.SegmentPlan;
import com.brunobat.rucmemory.analysis.service.AnalysisAgentService;
import com.brunobat.rucmemory.analysis.service.SegmentationAgentService;
import com.brunobat.rucmemory.transcription.model.Transcript;
import com.brunobat.rucmemory.transcription.model.TranscriptPiece;
import com.brunobat.rucmemory.transcription.service.SpeechToTextService;

import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.QuarkusTestProfile;
import io.quarkus.test.junit.TestProfile;

/** Runs in its own application (own profile and roots), so "before any run" really is before any run. */
@QuarkusTest
@TestProfile(ExportResourceTest.Roots.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ExportResourceTest {

    static final Path IN = Path.of("target/rest-export/in");
    static final Path OUT = Path.of("target/rest-export/out");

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

    @BeforeAll
    static void freshRoots() throws Exception {
        RestTestSupport.recreate(IN);
        RestTestSupport.recreate(OUT);
        Files.write(IN.resolve("20040316230000.wav"), RestTestSupport.MP3);
    }

    @Test
    @Order(1)
    void nothingIsServedBeforeTheFirstRun() {
        given().get("/api/runs/latest").then().statusCode(404);
        for (String name : List.of("programs.csv", "guests.csv", "headlines.csv")) {
            given().get("/api/export/" + name).then().statusCode(404);
        }
    }

    @Test
    @Order(2)
    void downloadsAreTheFilesOnDisk() throws Exception {
        when(speechToText.transcribe(any(), any())).thenReturn(new Transcript("pt",
                List.of(new TranscriptPiece(0, 30, "Notícias; \"greve\"."))));
        when(segmentation.segment(any(), anyLong(), any()))
                .thenReturn(new SegmentPlan(List.of(new PlannedSegment(0, 3600, PROGRAM, true, true))));
        when(analysis.analyse(any(), any(), any(), any())).thenReturn(new AnalysisReply("Noticiário RUC", "",
                List.of("Maria Reis"), "", "NEWS", "", List.of("Greve; \"já\""), "Há greve.\nE eleições.", false, ""));
        String runId = given().post("/api/runs").then().statusCode(202).extract().jsonPath().getString("runId");
        assertEquals("COMPLETED", RestTestSupport.awaitFinished(runId).getString("status"));

        for (String name : List.of("programs.csv", "guests.csv", "headlines.csv")) {
            byte[] served = given().get("/api/export/" + name).then().statusCode(200)
                    .contentType("text/csv; charset=UTF-8").extract().asByteArray();
            assertArrayEquals(Files.readAllBytes(OUT.resolve("csv").resolve(name)), served, name);
        }
    }

    @ParameterizedTest
    @Order(3)
    @ValueSource(strings = { "state.csv", "programs.txt", "..%2Fcsv%2Fprograms.csv", "..%2Fstate.csv",
            "%2E%2E%2Fprograms.csv" })
    void otherNamesAreNotFound(String name) {
        given().urlEncodingEnabled(false).get("/api/export/" + name).then().statusCode(404);
    }
}
