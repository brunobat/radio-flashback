package com.brunobat.rucmemory.cli;

import java.io.PrintWriter;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.Callable;

import jakarta.inject.Inject;

import com.brunobat.rucmemory.config.RucConfig;
import com.brunobat.rucmemory.ingestion.model.InvalidRunRequestException;
import com.brunobat.rucmemory.ingestion.model.RunResult;
import com.brunobat.rucmemory.ingestion.service.RunService;

import picocli.CommandLine.Command;
import picocli.CommandLine.Model.CommandSpec;
import picocli.CommandLine.Option;
import picocli.CommandLine.Spec;

@Command(name = "ingest", description = "Processes every broadcast file under the input root, one at a time.")
public class IngestCommand implements Callable<Integer> {

    static final int EXIT_OK = 0;
    static final int EXIT_FILES_FAILED = 1;
    public static final int EXIT_CANNOT_RUN = 2;

    @Option(names = "--input", description = "Input root (default: ruc.input-root)")
    Path input;

    @Option(names = "--output", description = "Output root (default: ruc.output-root)")
    Path output;

    @Spec
    CommandSpec spec;

    @Inject
    RucConfig config;

    @Inject
    RunService runService;

    @Override
    public Integer call() {
        PrintWriter out = spec.commandLine().getOut();
        PrintWriter err = spec.commandLine().getErr();
        Optional<Path> inputRoot = Optional.ofNullable(input).or(config::inputRoot);
        if (inputRoot.isEmpty()) {
            err.println("No input root: pass --input or set ruc.input-root");
            return EXIT_CANNOT_RUN;
        }
        Path outputRoot = output != null ? output : config.outputRoot();
        RunResult result;
        try {
            result = runService.run(inputRoot.get(), outputRoot);
        } catch (InvalidRunRequestException e) {
            err.println(e.getMessage());
            return EXIT_CANNOT_RUN;
        }
        printSummary(out, result);
        return result.failed().isEmpty() ? EXIT_OK : EXIT_FILES_FAILED;
    }

    private static void printSummary(PrintWriter out, RunResult result) {
        out.printf("processed: %d, already done: %d, skipped (invalid name): %d, skipped (other): %d, failed: %d%n",
                result.processed(), result.alreadyDone(), result.skippedInvalidName(), result.skippedOther(),
                result.failed().size());
        result.skipped().forEach(s -> out.printf("skipped: %s (%s)%n", s.relativePath(), s.reason()));
        result.failed().forEach(f -> out.printf("failed: %s (%s)%n", f.relativePath(), f.reason()));
        out.printf("exported: %d rows to %s%n", result.exportedRows(), result.csvDir());
        out.flush();
    }
}
