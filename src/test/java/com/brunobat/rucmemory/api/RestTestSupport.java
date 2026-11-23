package com.brunobat.rucmemory.api;

import static io.restassured.RestAssured.given;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.stream.Stream;

import io.restassured.path.json.JsonPath;

/**
 * Helpers shared by the REST tests, which run against the fixed input and output roots of their test profile.
 */
final class RestTestSupport {

    static final byte[] MP3 = { 'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0 };

    private RestTestSupport() {
    }

    static void recreate(Path dir) throws IOException {
        if (Files.exists(dir)) {
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(p);
                }
            }
        }
        Files.createDirectories(dir);
    }

    /** Polls the run until it is no longer running. */
    static JsonPath awaitFinished(String runId) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(20));
        while (Instant.now().isBefore(deadline)) {
            JsonPath status = given().get("/api/runs/" + runId).then().statusCode(200).extract().jsonPath();
            if (!"RUNNING".equals(status.getString("status"))) {
                return status;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("run " + runId + " still running");
    }
}
