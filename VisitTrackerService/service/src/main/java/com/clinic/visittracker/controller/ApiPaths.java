package com.clinic.visittracker.controller;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApiPaths {

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class VisitPaths {

        public static final String VISITS = "/api/v1/visits";
        public static final String VISIT = VISITS + "/{id}";
        public static final String VISIT_STATUS = VISIT + "/status";
    }

    @NoArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class PerformancePaths {

        public static final String PERFORMANCE = "/api/v1/performance";
    }
}
