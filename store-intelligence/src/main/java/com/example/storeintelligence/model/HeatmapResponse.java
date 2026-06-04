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
public class HeatmapResponse {

    @JsonProperty("store_id")
    private String storeId;

    @JsonProperty("window_start")
    private Instant windowStart;

    @JsonProperty("data_confidence")
    private boolean dataConfidence;    // false if < 20 sessions

    private List<ZoneHeatmap> zones;
}

