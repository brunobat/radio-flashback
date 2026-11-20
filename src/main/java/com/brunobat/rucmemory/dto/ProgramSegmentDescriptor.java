package com.brunobat.rucmemory.dto;

public record ProgramSegmentDescriptor(
        double startSecond,
        double endSecond,
        String label
) {}