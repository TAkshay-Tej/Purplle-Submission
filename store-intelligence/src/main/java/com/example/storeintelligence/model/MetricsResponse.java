package com.example.storeintelligence.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MetricsResponse {

    @JsonProperty("store_id")
    private String storeId;

    @JsonProperty("window_start")
    private Instant windowStart;

    @JsonProperty("unique_visitors")
    private long uniqueVisitors;

    @JsonProperty("conversion_rate")
    private double conversionRate;

    @JsonProperty("avg_dwell_per_zone")
    private Map<String, Long> avgDwellPerZone;

    @JsonProperty("current_queue_depth")
    private int currentQueueDepth;

    @JsonProperty("abandonment_rate")
    private double abandonmentRate;

    @JsonProperty("total_billing_visitors")
    private long totalBillingVisitors;
}

