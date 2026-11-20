package com.brunobat.rucmemory.cli;

import picocli.CommandLine.IExecutionExceptionHandler;
import picocli.CommandLine.ParseResult;
import picocli.CommandLine;

/**
 * Reports an unexpected failure with the "cannot run" exit code, so a crash is never mistaken for a run in which
 * only some files failed.
 */
class UnexpectedErrorHandler implements IExecutionExceptionHandler {

    @Override
    public int handleExecutionException(Exception ex, CommandLine commandLine, ParseResult parseResult) {
        commandLine.getErr().println("Unexpected error: " + ex);
        commandLine.getErr().flush();
        return IngestCommand.EXIT_CANNOT_RUN;
    }
}
