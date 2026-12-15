package com.vinay.eventprocessor.event;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateEventRequest(
        @NotBlank @Size(max = 64) String eventId,
        @NotBlank @Size(max = 100) String type,
        @NotBlank String payload) { }