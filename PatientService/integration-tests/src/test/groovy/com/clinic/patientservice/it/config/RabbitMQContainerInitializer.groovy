package com.clinic.patientservice.it.config

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.containers.RabbitMQContainer

/**
 * RabbitMQ Testcontainer. @ServiceConnection feeds the rabbit properties
 * to the context; the container is static so every cached context reuses it.
 */
@TestConfiguration(proxyBeanMethods = false)
class RabbitMQContainerInitializer {

    static final RabbitMQContainer RABBITMQ =
            new RabbitMQContainer("rabbitmq:3.13-management-alpine")

    @Bean
    @ServiceConnection
    RabbitMQContainer rabbitContainer() {
        RABBITMQ
    }
}
