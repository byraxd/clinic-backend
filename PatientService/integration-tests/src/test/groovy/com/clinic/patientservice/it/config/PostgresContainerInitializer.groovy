package com.clinic.patientservice.it.config

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.containers.PostgreSQLContainer

/**
 * PostgreSQL Testcontainer. @ServiceConnection feeds the datasource properties
 * to the context; the container is static so every cached context reuses it.
 */
@TestConfiguration(proxyBeanMethods = false)
class PostgresContainerInitializer {

    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:16-alpine")
                    .withDatabaseName("patients_db")
                    .withUsername("clinic")
                    .withPassword("clinic")

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        POSTGRES
    }
}
