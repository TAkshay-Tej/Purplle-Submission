package com.example.storeintelligence.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnomaliesResponse {

    @JsonProperty("store_id")
    private String storeId;

    @JsonProperty("checked_at")
    private Instant checkedAt;

    private List<Anomaly> anomalies;
}

