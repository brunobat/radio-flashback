package com.brunobat.rucmemory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "program_segments")
public class ProgramSegment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "broadcast_file_id", nullable = false)
    private BroadcastFile broadcastFile;

    // Relative times within the file (seconds from start)
    @Column(nullable = false)
    private Double startSecond;

    @Column(nullable = false)
    private Double endSecond;

    // Absolute times based on filename datetime + offset
    @Column(nullable = false)
    private LocalDateTime absoluteStartTime;

    @Column(nullable = false)
    private LocalDateTime absoluteEndTime;

    // Metadata extracted by the agent
    private String programName;
    private String author;             // main host
    @Column(length = 1024)
    private String guests;             // comma-separated list or JSON
    private String soundTechnician;    // if mentioned

    @Enumerated(EnumType.STRING)
    private ProgramType programType;   // MUSIC, INTERVIEW, NEWS, SPORT, MISC

    private String dominantMusicGenre; // only relevant if MUSIC

    // For discrepancy handling
    private Boolean hasDiscrepancy;
    @Column(length = 2048)
    private String discrepancyDescription; // e.g. mismatch between filename datetime and what host said

    // Optional: what host explicitly said
    private LocalDateTime hostMentionedDateTime;
    private String hostMentionedProgramName;

    // Raw transcript for this segment
    @Lob
    @Column(columnDefinition = "TEXT")
    private String rawTranscript;
    // For interviews & news
    @Lob
    @Column(columnDefinition = "TEXT")
    private String headlines;      // e.g. one headline per line
    @Lob
    @Column(columnDefinition = "TEXT")
    private String mainContents;   // summary paragraph
}
