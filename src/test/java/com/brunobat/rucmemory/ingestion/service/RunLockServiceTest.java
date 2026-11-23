package com.brunobat.rucmemory.ingestion.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.ingestion.model.RunInProgressException;

class RunLockServiceTest {

    @TempDir
    Path out;

    private final RunLockService locks = new RunLockService();

    @Test
    void secondRunOnTheSameOutputIsRefusedWhileTheFirstHoldsTheLock() {
        try (RunLockService.Lock first = locks.acquire(out)) {
            RunInProgressException e = assertThrows(RunInProgressException.class, () -> locks.acquire(out));
            assertTrue(e.getMessage().contains("pid=" + ProcessHandle.current().pid()), e.getMessage());
            // a separate service instance in the same process is excluded too
            assertThrows(RunInProgressException.class, () -> new RunLockService().acquire(out));
        }
    }

    @Test
    void lockIsAvailableAgainOnceReleased() {
        locks.acquire(out).close();
        locks.acquire(out).close();
    }

    @Test
    void lockLeftByADeadProcessIsTakenOver() throws IOException {
        // what a killed run leaves behind: the file, but no live operating-system lock on it
        Files.writeString(out.resolve(".lock"), "pid=999999999 started=2004-03-16T00:00:00Z");

        try (RunLockService.Lock lock = locks.acquire(out)) {
            assertTrue(Files.readString(out.resolve(".lock")).startsWith("pid=" + ProcessHandle.current().pid()));
        }
    }

    @Test
    void differentOutputRootsDoNotExcludeEachOther() {
        try (RunLockService.Lock a = locks.acquire(out.resolve("a"));
                RunLockService.Lock b = locks.acquire(out.resolve("b"))) {
            assertTrue(Files.exists(out.resolve("b/.lock")));
        }
    }

    private static Process holdInAnotherProcess(Path out) throws IOException {
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        Process child = new ProcessBuilder(java.toString(), "-cp", System.getProperty("java.class.path"),
                LockHolder.class.getName(), out.toString()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        String line = new BufferedReader(new InputStreamReader(child.getInputStream(), StandardCharsets.UTF_8))
                .readLine();
        assertEquals(LockHolder.HOLDING, line, "lock holder did not start");
        return child;
    }

    @Test
    void lockHeldByAnotherProcessIsRespected() throws Exception {
        Process child = holdInAnotherProcess(out);
        try {
            RunInProgressException e = assertThrows(RunInProgressException.class, () -> locks.acquire(out));
            assertTrue(e.getMessage().contains("pid=" + child.pid()), e.getMessage());
        } finally {
            child.getOutputStream().close();
            assertTrue(child.waitFor(20, TimeUnit.SECONDS));
        }
        locks.acquire(out).close();
    }

    @Test
    void refusedAttemptInThisProcessKeepsOtherProcessesOut() throws Exception {
        try (RunLockService.Lock held = locks.acquire(out)) {
            assertThrows(RunInProgressException.class, () -> new RunLockService().acquire(out));

            Path java = Path.of(System.getProperty("java.home"), "bin", "java");
            Process child = new ProcessBuilder(java.toString(), "-cp", System.getProperty("java.class.path"),
                    LockHolder.class.getName(), out.toString()).redirectErrorStream(true).start();
            child.getOutputStream().close();
            assertTrue(child.waitFor(20, TimeUnit.SECONDS));
            String output = new String(child.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(output.contains("Another run is in progress"), output);
        }
    }
}
