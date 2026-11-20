package com.brunobat.rucmemory.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import picocli.CommandLine;
import picocli.CommandLine.Command;

class ExitCodeTest {

    @Command(name = "boom")
    static class Boom implements Callable<Integer> {
        @Override
        public Integer call() {
            throw new UncheckedIOException(new AccessDeniedException("/archive/2005"));
        }
    }

    @Test
    void unexpectedErrorExitsWithCannotRun() {
        StringWriter err = new StringWriter();
        CommandLine commandLine = new CommandLine(new Boom())
                .setExecutionExceptionHandler(new UnexpectedErrorHandler())
                .setErr(new PrintWriter(err));

        assertEquals(2, commandLine.execute());
        assertTrue(err.toString().contains("/archive/2005"), err.toString());
    }
}
