package com.example.storeintelligence.service;

import com.example.storeintelligence.model.HealthResponse;
import com.example.storeintelligence.model.StoreEvent;
import com.example.storeintelligence.model.StoreHealth;
import com.example.storeintelligence.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class HealthService {

    @Value("${store.stale-feed-threshold-minutes:10}")
    private long staleFeedThresholdMinutes;

    private final EventRepository repo;

    public HealthResponse getHealth() {
        Instant now = Instant.now();
        List<String> storeIds = repo.findAllStoreIds();
        List<StoreHealth> storeHealthList = new ArrayList<>();
        boolean anyDegraded = false;

        for (String storeId : storeIds) {
            Optional<StoreEvent> latest = repo.findTopByStoreIdOrderByTimestampDesc(storeId);
            if (latest.isEmpty()) {
                storeHealthList.add(StoreHealth.builder()
                        .storeId   (storeId)
                        .lastEventAt(null)
                        .lagMinutes (null)
                        .feedStatus ("NO_DATA")
                        .build());
                anyDegraded = true;
                continue;
            }

            Instant lastEventAt = latest.get().getTimestamp();
            long lagMinutes     = ChronoUnit.MINUTES.between(lastEventAt, now);
            String feedStatus   = lagMinutes > staleFeedThresholdMinutes ? "STALE_FEED" : "LIVE";
            if ("STALE_FEED".equals(feedStatus)) anyDegraded = true;

            storeHealthList.add(StoreHealth.builder()
                    .storeId    (storeId)
                    .lastEventAt(lastEventAt)
                    .lagMinutes (lagMinutes)
                    .feedStatus (feedStatus)
                    .build());
        }

        return HealthResponse.builder()
                .status    (anyDegraded ? "DEGRADED" : "OK")
                .checkedAt (now)
                .stores    (storeHealthList)
                .build();
    }
}
