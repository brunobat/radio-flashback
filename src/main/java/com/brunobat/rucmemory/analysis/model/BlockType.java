package com.brunobat.rucmemory.analysis.model;

/**
 * Kind of a segment inside one hour of broadcast.
 */
public enum BlockType {
    /** a show: news, an interview, a music show, sport, ... */
    PROGRAM,
    /** publicity, an hour marker and/or jingles */
    STATION_BREAK
}
