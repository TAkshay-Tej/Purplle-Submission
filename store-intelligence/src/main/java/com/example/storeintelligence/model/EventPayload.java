package com.example.storeintelligence.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EventPayload {

    @NotBlank(message = "event_id is required")
    @JsonProperty("event_id")
    private String eventId;

    @NotBlank(message = "store_id is required")
    @JsonProperty("store_id")
    private String storeId;

    @NotBlank(message = "camera_id is required")
    @JsonProperty("camera_id")
    private String cameraId;

    @NotBlank(message = "visitor_id is required")
    @JsonProperty("visitor_id")
    private String visitorId;

    @NotBlank(message = "event_type is required")
    @JsonProperty("event_type")
    private String eventType;

    @NotNull(message = "timestamp is required")
    private Instant timestamp;

    @JsonProperty("zone_id")
    private String zoneId;

    @Min(0)
    @JsonProperty("dwell_ms")
    private long dwellMs = 0;

    @JsonProperty("is_staff")
    private boolean isStaff = false;

    @DecimalMin("0.0") @DecimalMax("1.0")
    private double confidence;

    private MetadataPayload metadata;
}

