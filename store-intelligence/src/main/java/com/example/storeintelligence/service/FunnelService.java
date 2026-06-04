package com.example.storeintelligence.service;

import com.example.storeintelligence.model.FunnelResponse;
import com.example.storeintelligence.model.FunnelStage;
import com.example.storeintelligence.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class FunnelService {

    private final EventRepository repo;

    public FunnelResponse getFunnel(String storeId) {

        Instant since = Instant.now().truncatedTo(ChronoUnit.DAYS);

        // Stage 1: unique visitors who entered
        List<String> entered = repo.findEnteredVisitors(storeId, since);

        if (entered.isEmpty()) {
            entered = repo.findAllObservedVisitors(storeId, since);
        }
        int entryCount = entered.size();

        // Stage 2: of those, who visited a product zone
        List<String> zoneVisitors = repo.findZoneVisitors(storeId, since);
        Set<String> zoneSet = new HashSet<>(zoneVisitors);
        // Only count visitors who also entered (deduplicate re-entries)
        Set<String> enteredSet = new HashSet<>(entered);
        zoneSet.retainAll(enteredSet);
        int zoneCount = zoneSet.size();

        // Stage 3: who reached billing
        List<String> billingVisitors = repo.findBillingVisitors(storeId, since);
        Set<String> billingSet = new HashSet<>(billingVisitors);
        billingSet.retainAll(enteredSet);
        int billingCount = billingSet.size();

        // Stage 4: purchased = billing visitors who are not abandonments
        // We use billing visitors as a proxy for purchase (POS correlation)
        // Abandonment visitors are those who left billing without purchase
        long abandonments = repo.countAbandonments(storeId, since);
        int purchaseCount = (int) Math.max(0, billingCount - abandonments);

        // Drop-off percentages
        double drop1 = dropOff(entryCount,   entryCount);    // 0% at stage 1
        double drop2 = dropOff(entryCount,   zoneCount);
        double drop3 = dropOff(zoneCount,    billingCount);
        double drop4 = dropOff(billingCount, purchaseCount);

        List<FunnelStage> stages = List.of(
                FunnelStage.builder().stage("ENTRY")        .count(entryCount)   .dropOffPct(drop1).build(),
                FunnelStage.builder().stage("ZONE_VISIT")   .count(zoneCount)    .dropOffPct(drop2).build(),
                FunnelStage.builder().stage("BILLING_QUEUE").count(billingCount) .dropOffPct(drop3).build(),
                FunnelStage.builder().stage("PURCHASE")     .count(purchaseCount).dropOffPct(drop4).build()
        );

        return FunnelResponse.builder()
                .storeId    (storeId)
                .windowStart(since)
                .stages     (stages)
                .build();
    }

    // % lost from previous stage to current
    private double dropOff(int previous, int current) {
        if (previous == 0) return 0.0;
        double pct = (1.0 - (double) current / previous) * 100.0;
        return Math.round(pct * 100.0) / 100.0;
    }
}