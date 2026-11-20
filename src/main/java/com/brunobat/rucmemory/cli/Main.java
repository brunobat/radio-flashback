package com.brunobat.rucmemory.cli;

import jakarta.inject.Inject;

import io.quarkus.runtime.Quarkus;
import io.quarkus.runtime.QuarkusApplication;
import io.quarkus.runtime.annotations.QuarkusMain;
import picocli.CommandLine;

@QuarkusMain
public class Main implements QuarkusApplication {

    private static final String HTTP_HOST_ENABLED = "quarkus.http.host-enabled";

    @Inject
    CommandLine.IFactory factory;

    public static void main(String... args) {
        // Only the server needs the HTTP listener; batch commands must not compete with a running server for its port
        boolean serve = args.length > 0 && ServeCommand.NAME.equals(args[0]);
        if (!serve && System.getProperty(HTTP_HOST_ENABLED) == null) {
            System.setProperty(HTTP_HOST_ENABLED, "false");
        }
        Quarkus.run(Main.class, args);
    }

    @Override
    public int run(String... args) {
        return new CommandLine(new RucMemoryCommand(), factory)
                .setExecutionExceptionHandler(new UnexpectedErrorHandler())
                .execute(args);
    }
}
