package com.clinic.patientservice.it.config

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.testcontainers.containers.GenericContainer

/**
 * Redis Testcontainer. @ServiceConnection feeds the redis properties
 * to the context; the container is static so every cached context reuses it.
 */
@TestConfiguration(proxyBeanMethods = false)
class RedisContainerInitializer {

    static final GenericContainer REDIS =
            new GenericContainer("redis:7-alpine").withExposedPorts(6379)

    @Bean
    @ServiceConnection(name = "redis")
    GenericContainer redisContainer() {
        REDIS
    }
}
