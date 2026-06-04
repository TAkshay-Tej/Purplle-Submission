package com.example.storeintelligence.service;

import com.example.storeintelligence.model.MetricsResponse;
import com.example.storeintelligence.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MetricsService {

    private final EventRepository repo;

    public MetricsResponse getMetrics(String storeId) {

        // Window = today from midnight UTC
        Instant windowStart = Instant.now().truncatedTo(ChronoUnit.DAYS);

        long uniqueVisitors = repo.countUniqueVisitors(storeId, windowStart);

        if (uniqueVisitors == 0) {
            uniqueVisitors =
                    repo.countAllObservedVisitors(storeId, windowStart);
        }
        long billingVisitors   = repo.countBillingVisitors(storeId, windowStart);
        long abandonments      = repo.countAbandonments(storeId, windowStart);

        // Conversion rate = billing visitors / unique visitors
        double conversionRate  = uniqueVisitors > 0
                ? (double) billingVisitors / uniqueVisitors
                : 0.0;

        // Abandonment rate = abandonments / billing visitors
        double abandonmentRate = billingVisitors > 0
                ? (double) abandonments / billingVisitors
                : 0.0;

        // Avg dwell per zone
        List<Object[]> dwellRows = repo.avgDwellPerZone(storeId, windowStart);
        Map<String, Long> avgDwellPerZone = new HashMap<>();
        for (Object[] row : dwellRows) {
            String zoneId   = (String) row[0];
            Double avgDwell = row[1] instanceof Double d ? d : ((Number) row[1]).doubleValue();
            avgDwellPerZone.put(zoneId, avgDwell.longValue());
        }

        // Current queue depth
        Integer rawDepth       = repo.currentQueueDepth(storeId, windowStart);
        int currentQueueDepth  = rawDepth != null ? rawDepth : 0;

        return MetricsResponse.builder()
                .storeId            (storeId)
                .windowStart        (windowStart)
                .uniqueVisitors     (uniqueVisitors)
                .conversionRate     (round(conversionRate))
                .avgDwellPerZone    (avgDwellPerZone)
                .currentQueueDepth  (currentQueueDepth)
                .abandonmentRate    (round(abandonmentRate))
                .totalBillingVisitors(billingVisitors)
                .build();
    }

    private double round(double val) {
        return Math.round(val * 10000.0) / 10000.0;
    }
}