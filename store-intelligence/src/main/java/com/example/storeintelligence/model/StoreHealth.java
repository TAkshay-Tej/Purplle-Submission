package com.example.storeintelligence.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StoreHealth {

    @JsonProperty("store_id")
    private String storeId;

    @JsonProperty("last_event_at")
    private Instant lastEventAt;

    @JsonProperty("lag_minutes")
    private Long lagMinutes;

    @JsonProperty("feed_status")
    private String feedStatus;         // LIVE | STALE_FEED | NO_DATA
}

