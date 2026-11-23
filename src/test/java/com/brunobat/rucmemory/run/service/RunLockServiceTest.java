package com.brunobat.rucmemory.run.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.brunobat.rucmemory.run.model.RunInProgressException;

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
}
