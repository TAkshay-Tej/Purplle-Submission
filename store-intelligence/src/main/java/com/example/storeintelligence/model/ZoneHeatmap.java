package com.example.storeintelligence.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ZoneHeatmap {

    @JsonProperty("zone_id")
    private String zoneId;

    @JsonProperty("visit_count")
    private int visitCount;

    @JsonProperty("avg_dwell_ms")
    private long avgDwellMs;

    private int score;                 // 0–100 normalised
}

