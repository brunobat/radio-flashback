package com.brunobat.rucmemory.client.whisper.model;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * The part of a {@code verbose_json} transcription response that is used.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record WhisperResponse(String language, List<Segment> segments) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Segment(double start, double end, String text) {
    }
}
