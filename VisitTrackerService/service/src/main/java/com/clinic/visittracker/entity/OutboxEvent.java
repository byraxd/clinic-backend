package com.clinic.visittracker.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxEvent {

    private Long id;
    private UUID eventId;
    private String exchange;
    private String routingKey;
    private String payload;
    private Instant createdAt;
    private Instant publishedAt;
}
