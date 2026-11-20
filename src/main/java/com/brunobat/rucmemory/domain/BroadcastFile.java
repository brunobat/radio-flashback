package com.brunobat.rucmemory.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Table(name = "broadcast_files")
public class BroadcastFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Original filename, e.g. 20040316000011.wav
    @Column(nullable = false, unique = true)
    private String originalFileName;

    // Optional: full path or URI
    private String filePath;

    // Parsed from filename (yyyyMMddHHmmss)
    @Column(nullable = false)
    private LocalDateTime airDateTimeFromFilename;

    private String station = "Radio Universidade de Coimbra";

    @OneToMany(mappedBy = "broadcastFile", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ProgramSegment> segments;

    // Optional: global discrepancy info, if you want
    private Boolean hasAnyDiscrepancy;
}