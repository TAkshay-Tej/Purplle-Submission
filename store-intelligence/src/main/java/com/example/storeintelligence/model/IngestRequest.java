package com.example.storeintelligence.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Data
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class IngestRequest {

    @NotEmpty(message = "events list must not be empty")
    @Size(max = 500, message = "batch size must not exceed 500")
    @Valid
    private List<EventPayload> events;
}

