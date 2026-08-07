package com.clinic.visittracker.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Visit {

    private Long id;
    private Long patientId;
    private String doctorName;
    private Instant startTime;
    private Instant endTime;
    private VisitStatus status;
    private String reason;
    private Instant createdAt;
    private Instant updatedAt;
}
