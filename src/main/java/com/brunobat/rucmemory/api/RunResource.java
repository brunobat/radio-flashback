package com.brunobat.rucmemory.api;

import java.nio.file.Path;
import java.util.concurrent.RejectedExecutionException;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import jakarta.ws.rs.core.Response;

import org.eclipse.microprofile.context.ManagedExecutor;
import org.jboss.logging.Logger;

import com.brunobat.rucmemory.config.RucConfig;
import com.brunobat.rucmemory.ingestion.model.InvalidRunRequestException;
import com.brunobat.rucmemory.ingestion.model.RunInProgressException;
import com.brunobat.rucmemory.ingestion.model.RunResult;
import com.brunobat.rucmemory.ingestion.service.RunLockService;
import com.brunobat.rucmemory.ingestion.service.RunRegistryService;
import com.brunobat.rucmemory.ingestion.service.RunService;

/**
 * Starts ingestion runs over the configured input and output roots and reports on them.
 */
@jakarta.ws.rs.Path("/api/runs")
@Produces(MediaType.APPLICATION_JSON)
public class RunResource {

    static final String NO_INPUT_ROOT = "No input root: set ruc.input-root";

    private static final Logger LOG = Logger.getLogger(RunResource.class);

    @Inject
    RunService runService;

    @Inject
    RunLockService runLock;

    @Inject
    RunRegistryService registry;

    @Inject
    RucConfig config;

    @Inject
    ManagedExecutor executor;

    /**
     * Starts a run in the background; 202 with its status, or 409 while another run holds the output root.
     */
    @POST
    public Response start() {
        Path outputRoot = config.outputRoot();
        RunLockService.Lock lock;
        try {
            // taken here, so a refusal is answered right away rather than reported later as a failed run
            lock = runLock.acquire(outputRoot);
        } catch (RunInProgressException e) {
            return Response.status(Status.CONFLICT).entity(new ApiError(e.getMessage())).build();
        }
        RunRegistryService.Tracker tracker = registry.start();
        try {
            executor.execute(() -> run(tracker, lock, outputRoot));
        } catch (RejectedExecutionException e) {
            lock.close();
            tracker.failed("Run could not be scheduled: " + e.getMessage());
        }
        return Response.accepted(registry.status(tracker.runId()).orElseThrow()).build();
    }

    private void run(RunRegistryService.Tracker tracker, RunLockService.Lock lock, Path outputRoot) {
        RunResult result;
        // the lock is released before the final status is published, so a client that sees the run finished can
        // start the next one straight away
        try (lock) {
            Path inputRoot = config.inputRoot().orElseThrow(() -> new InvalidRunRequestException(NO_INPUT_ROOT));
            result = runService.runHoldingLock(inputRoot, outputRoot, tracker);
        } catch (InvalidRunRequestException e) {
            tracker.failed(e.getMessage());
            return;
        } catch (RuntimeException e) {
            LOG.error("Run " + tracker.runId() + " stopped unexpectedly", e);
            tracker.failed("Unexpected error: " + e);
            return;
        }
        tracker.completed(result);
    }

    @GET
    @jakarta.ws.rs.Path("/latest")
    public Response latest() {
        return registry.latest().map(s -> Response.ok(s).build())
                .orElseGet(() -> Response.status(Status.NOT_FOUND).entity(new ApiError("No run yet")).build());
    }

    @GET
    @jakarta.ws.rs.Path("/{runId}")
    public Response status(@PathParam("runId") String runId) {
        return registry.status(runId).map(s -> Response.ok(s).build())
                .orElseGet(() -> Response.status(Status.NOT_FOUND).entity(new ApiError("Unknown run " + runId))
                        .build());
    }
}
