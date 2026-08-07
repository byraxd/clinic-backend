package com.clinic.patientservice.config

import com.clinic.patientservice.service.dto.PatientDto
import org.springframework.data.redis.cache.RedisCacheManager
import spock.lang.Specification

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class CacheConfigSpec extends Specification {

    CacheConfig config = new CacheConfig()

    def "customizer registers the patients cache with the configured TTL"() {
        given:
        def builder = RedisCacheManager.builder()

        when:
        config.patientsCacheCustomizer(Duration.ofMinutes(10)).customize(builder)

        then:
        def cacheConfig = builder.getCacheConfigurationFor(CacheConfig.PATIENTS_CACHE).orElseThrow()
        cacheConfig.ttl == Duration.ofMinutes(10)
    }

    def "TTL is taken from the property, not hardcoded"() {
        given:
        def builder = RedisCacheManager.builder()

        when:
        config.patientsCacheCustomizer(Duration.ofSeconds(42)).customize(builder)

        then:
        builder.getCacheConfigurationFor(CacheConfig.PATIENTS_CACHE).orElseThrow().ttl == Duration.ofSeconds(42)
    }

    def "value serializer round-trips a PatientDto including java.time fields"() {
        given:
        def builder = RedisCacheManager.builder()
        config.patientsCacheCustomizer(Duration.ofMinutes(10)).customize(builder)
        def pair = builder.getCacheConfigurationFor(CacheConfig.PATIENTS_CACHE).orElseThrow()
                .valueSerializationPair
        def dto = new PatientDto(7L, "Jane", "Doe", LocalDate.parse("1990-05-01"),
                "jane@example.com", "+380501112233", LocalDate.parse("2026-08-01"),
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-02-01T00:00:00Z"))

        when:
        def restored = pair.read(pair.write(dto))

        then:
        restored == dto
    }

    def "value serializer keeps null server-owned fields null"() {
        given:
        def builder = RedisCacheManager.builder()
        config.patientsCacheCustomizer(Duration.ofMinutes(10)).customize(builder)
        def pair = builder.getCacheConfigurationFor(CacheConfig.PATIENTS_CACHE).orElseThrow()
                .valueSerializationPair
        def dto = new PatientDto(7L, "Jane", "Doe", LocalDate.parse("1990-05-01"),
                "jane@example.com", "+380501112233", null, null, null)

        expect:
        pair.read(pair.write(dto)) == dto
    }
}
