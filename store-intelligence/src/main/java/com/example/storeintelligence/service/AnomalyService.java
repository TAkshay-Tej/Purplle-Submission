package com.example.storeintelligence.service;

import com.example.storeintelligence.model.Anomaly;
import com.example.storeintelligence.model.AnomaliesResponse;
import com.example.storeintelligence.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AnomalyService {

    @Value("${store.anomaly.queue-spike-threshold:5}")
    private int queueSpikeThreshold;

    @Value("${store.anomaly.conversion-drop-threshold:0.20}")
    private double conversionDropThreshold;

    @Value("${store.anomaly.dead-zone-minutes:30}")
    private int deadZoneMinutes;

    private final EventRepository repo;

    public AnomaliesResponse getAnomalies(String storeId) {

        Instant now   = Instant.now();
        Instant today = now.truncatedTo(ChronoUnit.DAYS);
        List<Anomaly> anomalies = new ArrayList<>();

        // ── 1. QUEUE SPIKE ────────────────────────────────────────────────
        Integer maxQueue = repo.maxQueueDepth(storeId, today);
        if (maxQueue != null && maxQueue >= queueSpikeThreshold) {
            String severity = maxQueue >= queueSpikeThreshold * 2 ? "CRITICAL" : "WARN";
            anomalies.add(Anomaly.builder()
                    .type           ("QUEUE_SPIKE")
                    .severity       (severity)
                    .description    ("Billing queue reached depth " + maxQueue)
                    .suggestedAction("Send additional staff to billing counter immediately")
                    .metadata       (Map.of("max_queue_depth", maxQueue, "threshold", queueSpikeThreshold))
                    .build());
        }

        // ── 2. CONVERSION DROP vs 7-day average ───────────────────────────
        double todayRate = conversionRate(storeId, today, now);
        double sevenDayRate = sevenDayAvgRate(storeId, today);

        if (sevenDayRate > 0 && todayRate < sevenDayRate - conversionDropThreshold) {
            double dropPct = Math.round((sevenDayRate - todayRate) * 10000.0) / 100.0;
            String severity = dropPct > 30 ? "CRITICAL" : "WARN";
            anomalies.add(Anomaly.builder()
                    .type           ("CONVERSION_DROP")
                    .severity       (severity)
                    .description    (String.format(
                            "Conversion rate %.1f%% is %.1f%% below 7-day average %.1f%%",
                            todayRate * 100, dropPct, sevenDayRate * 100))
                    .suggestedAction("Review pricing, promotions, or staffing at billing")
                    .metadata       (Map.of(
                            "today_rate",       Math.round(todayRate * 10000.0) / 10000.0,
                            "seven_day_avg",    Math.round(sevenDayRate * 10000.0) / 10000.0,
                            "drop_pct",         dropPct))
                    .build());
        }

        // ── 3. DEAD ZONE — no visits in past N minutes ────────────────────
        Instant deadZoneCutoff = now.minus(deadZoneMinutes, ChronoUnit.MINUTES);
        List<Object[]> lastVisits = repo.lastVisitPerZone(storeId, today);

        for (Object[] row : lastVisits) {
            String  zoneId      = (String) row[0];
            Instant lastVisitAt = (Instant) row[1];

            if (lastVisitAt.isBefore(deadZoneCutoff)) {
                long minutesSince = ChronoUnit.MINUTES.between(lastVisitAt, now);
                anomalies.add(Anomaly.builder()
                        .type           ("DEAD_ZONE")
                        .severity       ("INFO")
                        .description    (String.format(
                                "Zone %s has had no customer visits for %d minutes", zoneId, minutesSince))
                        .suggestedAction("Check zone display, lighting, or consider a staff-led promotion")
                        .metadata       (Map.of("zone_id", zoneId, "minutes_since_last_visit", minutesSince))
                        .build());
            }
        }

        return AnomaliesResponse.builder()
                .storeId   (storeId)
                .checkedAt (now)
                .anomalies (anomalies)
                .build();
    }

    private double conversionRate(String storeId, Instant from, Instant to) {
        long visitors = repo.countVisitorsBetween(storeId, from, to);
        long billing  = repo.countBillingBetween(storeId, from, to);
        return visitors > 0 ? (double) billing / visitors : 0.0;
    }

    private double sevenDayAvgRate(String storeId, Instant today) {
        double total = 0.0;
        int days = 0;
        for (int i = 1; i <= 7; i++) {
            Instant dayStart = today.minus(i, ChronoUnit.DAYS);
            Instant dayEnd   = dayStart.plus(1, ChronoUnit.DAYS);
            long visitors    = repo.countVisitorsBetween(storeId, dayStart, dayEnd);
            if (visitors > 0) {
                total += conversionRate(storeId, dayStart, dayEnd);
                days++;
            }
        }
        return days > 0 ? total / days : 0.0;
    }
}