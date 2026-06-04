package com.example.storeintelligence.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Anomaly {
    private String type;               // QUEUE_SPIKE | CONVERSION_DROP | DEAD_ZONE
    private String severity;           // INFO | WARN | CRITICAL
    private String description;

    @JsonProperty("suggested_action")
    private String suggestedAction;

    private Map<String, Object> metadata;
}

