package com.clinic.patientservice.controller;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApiPaths {

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class PatientPaths {

        public static final String PATIENTS = "/api/v1/patients";
        public static final String PATIENT = PATIENTS + "/{id}";
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class PerformancePaths {

        public static final String PERFORMANCE = "/api/v1/performance";
    }
}
