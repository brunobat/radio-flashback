package com.brunobat.rucmemory.api;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Set;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;

import com.brunobat.rucmemory.catalog.service.CsvExportService;
import com.brunobat.rucmemory.config.RucConfig;
import com.brunobat.rucmemory.processing.model.OutputLayout;

/**
 * Serves the CSV files of the last export under the configured output root.
 */
@jakarta.ws.rs.Path("/api/export")
public class ExportResource {

    static final String CSV = "text/csv; charset=UTF-8";

    /** The only files served; any other name, including one trying to leave the folder, is not found. */
    private static final Set<String> FILES = Set.of(CsvExportService.PROGRAMS, CsvExportService.GUESTS,
            CsvExportService.HEADLINES);

    @Inject
    RucConfig config;

    @GET
    @jakarta.ws.rs.Path("/{name}")
    public Response download(@PathParam("name") String name) {
        if (!FILES.contains(name)) {
            return notFound("No such export: " + name);
        }
        Path file = new OutputLayout(config.outputRoot()).csvDir().resolve(name);
        try {
            // read whole: files are replaced atomically, so this is always one complete export
            return Response.ok(Files.readAllBytes(file), CSV).build();
        } catch (NoSuchFileException e) {
            return notFound("Not exported yet: " + name);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Response notFound(String message) {
        return Response.status(Status.NOT_FOUND).type("application/json").entity(new ApiError(message)).build();
    }
}
