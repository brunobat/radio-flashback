package com.brunobat.rucmemory.ingestion.service;

import java.nio.file.Path;

/**
 * Takes the run lock in a separate process, says so on stdout, and keeps it until stdin closes.
 */
public final class LockHolder {

    public static final String HOLDING = "holding";

    private LockHolder() {
    }

    public static void main(String[] args) throws Exception {
        try (RunLockService.Lock lock = new RunLockService().acquire(Path.of(args[0]))) {
            System.out.println(HOLDING);
            System.out.flush();
            while (System.in.read() >= 0) {
                // wait for the parent to close the pipe
            }
        }
    }
}
