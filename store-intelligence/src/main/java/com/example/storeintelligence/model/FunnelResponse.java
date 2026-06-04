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
public class FunnelResponse {

    @JsonProperty("store_id")
    private String storeId;

    @JsonProperty("window_start")
    private Instant windowStart;

    private List<FunnelStage> stages;
}

