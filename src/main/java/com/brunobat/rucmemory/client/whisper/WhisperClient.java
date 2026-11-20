package com.brunobat.rucmemory.client.whisper;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import org.jboss.resteasy.reactive.client.api.ClientMultipartForm;

import com.brunobat.rucmemory.client.whisper.model.WhisperResponse;

/**
 * OpenAI-compatible transcription endpoint, as exposed by faster-whisper-server and by whisper.cpp's server when
 * started with {@code --inference-path /v1/audio/transcriptions}.
 */
@Path("/v1/audio/transcriptions")
public interface WhisperClient {

    @POST
    @Consumes(MediaType.MULTIPART_FORM_DATA)
    @Produces(MediaType.APPLICATION_JSON)
    WhisperResponse transcribe(ClientMultipartForm form);
}
