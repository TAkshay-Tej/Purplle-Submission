package com.example.storeintelligence.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class EventError {
    @JsonProperty("event_id")
    private String eventId;
    private String reason;
}

