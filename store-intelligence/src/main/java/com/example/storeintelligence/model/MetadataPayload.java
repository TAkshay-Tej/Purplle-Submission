package com.example.storeintelligence.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MetadataPayload {

    @JsonProperty("queue_depth")
    private Integer queueDepth;

    @JsonProperty("sku_zone")
    private String skuZone;

    @JsonProperty("session_seq")
    private int sessionSeq = 0;
}

