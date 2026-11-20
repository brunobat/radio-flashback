package com.brunobat.rucmemory.service;

import com.brunobat.rucmemory.agent.SegmentAnalysisAgent;
import com.brunobat.rucmemory.agent.SegmentationAgent;
import com.brunobat.rucmemory.domain.BroadcastFile;
import com.brunobat.rucmemory.domain.ProgramSegment;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;

import java.nio.file.Path;
import java.time.LocalDateTime;

@ApplicationScoped
public class BroadcastProcessingService {

    @Inject
    AudioProcessingService audioProcessingService;   // wraps STT
    @Inject
    SegmentationAgent segmentationAgent;
    @Inject
    SegmentAnalysisAgent segmentAnalysisAgent;
    @Inject
    EntityManager em;

    public void processFile(Path filePath) {

        String fileName = filePath.getFileName().toString();
        LocalDateTime airDateTime = FileNameUtil.parseAirDateTime(fileName);

        // 1) Persist BroadcastFile
        BroadcastFile broadcastFile = new BroadcastFile();
        broadcastFile.setOriginalFileName(fileName);
        broadcastFile.setFilePath(filePath.toString());
        broadcastFile.setAirDateTimeFromFilename(airDateTime);
        em.persist(broadcastFile);

        // 2) Transcribe
        List<TranscriptSegment> transcriptSegments =
                audioProcessingService.transcribe(filePath.toFile());

        // 3) Segment
        String transcriptForPrompt = formatTranscriptForPrompt(transcriptSegments);
        String segmentationJson = segmentationAgent.segmentBroadcast(transcriptForPrompt);
        List<ProgramSegmentDescriptor> descriptors = parseSegmentationJson(segmentationJson);

        // 4) For each segment: analyze & persist
        boolean anyDiscrepancy = false;
        String airDateTimeIso = airDateTime.toString();

        for (ProgramSegmentDescriptor d : descriptors) {

            String segmentTranscript = sliceTranscript(transcriptSegments,
                    d.startSecond(), d.endSecond());

            String analysisJson = segmentAnalysisAgent.analyzeSegment(
                    segmentTranscript,
                    fileName,
                    airDateTimeIso
            );

            SegmentAnalysisResult result = parseAnalysisJson(analysisJson);

            ProgramSegment segment = new ProgramSegment();
            segment.setBroadcastFile(broadcastFile);
            segment.setStartSecond(d.startSecond());
            segment.setEndSecond(d.endSecond());
            segment.setAbsoluteStartTime(airDateTime.plusSeconds((long) d.startSecond()));
            segment.setAbsoluteEndTime(airDateTime.plusSeconds((long) d.endSecond()));
            segment.setRawTranscript(segmentTranscript);

            segment.setProgramName(result.programName());
            segment.setAuthor(result.author());
            segment.setGuests(result.guests());
            segment.setSoundTechnician(result.soundTechnician());

            segment.setProgramType(ProgramType.valueOf(result.programType()));
            segment.setDominantMusicGenre(result.dominantMusicGenre());

            segment.setHeadlines(result.headlines());
            segment.setMainContents(result.mainContents());

            segment.setHasDiscrepancy(result.hasDiscrepancy());
            segment.setDiscrepancyDescription(result.discrepancyDescription());
            segment.setHostMentionedProgramName(result.hostMentionedProgramName());

            if (result.hostMentionedDateTime() != null && !result.hostMentionedDateTime().isBlank()) {
                try {
                    segment.setHostMentionedDateTime(LocalDateTime.parse(result.hostMentionedDateTime()));
                } catch (Exception e) {
                    // if parsing fails, leave null
                }
            }

            if (Boolean.TRUE.equals(segment.getHasDiscrepancy())) {
                anyDiscrepancy = true;
            }

            em.persist(segment);
        }

        broadcastFile.setHasAnyDiscrepancy(anyDiscrepancy);

        // 5) Export CSV row(s) if needed
        exportCsvForBroadcast(broadcastFile);
    }

    private String formatTranscriptForPrompt(List<TranscriptSegment> segments) {
        StringBuilder sb = new StringBuilder();
        for (TranscriptSegment s : segments) {
            sb.append("[")
                    .append(s.startSecond())
                    .append(" - ")
                    .append(s.endSecond())
                    .append("] \"")
                    .append(s.text().replace("\"", "'"))
                    .append("\"\n");
        }
        return sb.toString();
    }

    private String sliceTranscript(List<TranscriptSegment> segments,
                                   double start, double end) {
        StringBuilder sb = new StringBuilder();
        for (TranscriptSegment s : segments) {
            if (s.endSecond() >= start && s.startSecond() <= end) {
                sb.append(s.text()).append(" ");
            }
        }
        return sb.toString().trim();
    }

    private void exportCsvForBroadcast(BroadcastFile broadcastFile) {
        // Load segments for this broadcastFile and write CSV.
        // e.g. query via JPA, then iterate and print.
    }
}
