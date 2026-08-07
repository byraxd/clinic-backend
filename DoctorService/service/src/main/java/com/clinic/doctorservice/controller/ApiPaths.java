package com.clinic.doctorservice.controller;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApiPaths {

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class DoctorPaths {

        public static final String DOCTORS = "/api/v1/doctors";
        public static final String DOCTOR = DOCTORS + "/{id}";
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class PerformancePaths {

        public static final String PERFORMANCE = "/api/v1/performance";
    }
}
