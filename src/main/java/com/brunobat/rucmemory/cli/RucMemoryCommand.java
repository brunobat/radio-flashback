package com.brunobat.rucmemory.cli;

import picocli.CommandLine.Command;

@Command(name = "ruc-memory", mixinStandardHelpOptions = true,
        description = "Catalogues Radio Universidade de Coimbra broadcast recordings.",
        subcommands = { IngestCommand.class, ServeCommand.class })
public class RucMemoryCommand {
}
