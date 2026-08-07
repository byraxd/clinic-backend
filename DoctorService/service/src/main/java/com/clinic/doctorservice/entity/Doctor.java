package com.clinic.doctorservice.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Row of the {@code doctor} table.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Doctor {

    private Long id;
    private String firstName;
    private String lastName;
    private String specialization;
    private String email;
    private String phone;
    private Instant createdAt;
    private Instant updatedAt;
}
