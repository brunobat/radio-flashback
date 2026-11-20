package com.brunobat.rucmemory.cli;

import java.util.concurrent.Callable;

import io.quarkus.runtime.Quarkus;
import picocli.CommandLine.Command;

@Command(name = ServeCommand.NAME, description = "Runs the REST API until the process is stopped.")
public class ServeCommand implements Callable<Integer> {

    static final String NAME = "serve";

    @Override
    public Integer call() {
        Quarkus.waitForExit();
        return 0;
    }
}
