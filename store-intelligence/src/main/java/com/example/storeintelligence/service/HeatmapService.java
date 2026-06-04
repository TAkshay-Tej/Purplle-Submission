package com.example.storeintelligence.service;

import com.example.storeintelligence.model.HeatmapResponse;
import com.example.storeintelligence.model.ZoneHeatmap;
import com.example.storeintelligence.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class HeatmapService {

    private static final int LOW_CONFIDENCE_THRESHOLD = 20;

    private final EventRepository repo;

    public HeatmapResponse getHeatmap(String storeId) {

        Instant since = Instant.now().truncatedTo(ChronoUnit.DAYS);

        List<Object[]> rows = repo.heatmapData(storeId, since);
        long totalSessions  = repo.countSessions(storeId, since);

        // Find max visit count for normalisation
        long maxVisits = rows.stream()
                .mapToLong(r -> ((Number) r[1]).longValue())
                .max()
                .orElse(1L);

        List<ZoneHeatmap> zones = new ArrayList<>();
        for (Object[] row : rows) {
            String zoneId    = (String) row[0];
            long visitCount  = ((Number) row[1]).longValue();
            long avgDwellMs  = row[2] != null ? ((Number) row[2]).longValue() : 0L;

            // Normalise 0–100
            int score = maxVisits > 0 ? (int) (visitCount * 100L / maxVisits) : 0;

            zones.add(ZoneHeatmap.builder()
                    .zoneId    (zoneId)
                    .visitCount((int) visitCount)
                    .avgDwellMs(avgDwellMs)
                    .score     (score)
                    .build());
        }

        // Sort highest score first
        zones.sort((a, b) -> Integer.compare(b.getScore(), a.getScore()));

        return HeatmapResponse.builder()
                .storeId        (storeId)
                .windowStart    (since)
                .dataConfidence (totalSessions >= LOW_CONFIDENCE_THRESHOLD)
                .zones          (zones)
                .build();
    }
}