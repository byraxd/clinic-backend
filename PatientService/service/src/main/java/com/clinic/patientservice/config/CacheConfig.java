package com.clinic.patientservice.config;

import com.clinic.patientservice.service.dto.PatientDto;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;

/**
 * Cache-aside on get-by-id: {@code @Cacheable} reads through the "patients" cache,
 * update/delete/visit-completed evict. TTL 10 minutes.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String PATIENTS_CACHE = "patients";

    @Bean
    public RedisCacheManagerBuilderCustomizer patientsCacheCustomizer(
            @Value("${app.cache.patient-ttl:10m}") Duration ttl) {
        JsonMapper mapper = JsonMapper.builder()
                .addModule(new JavaTimeModule())
                .build();
        Jackson2JsonRedisSerializer<PatientDto> serializer =
                new Jackson2JsonRedisSerializer<>(mapper, PatientDto.class);
        return builder -> builder.withCacheConfiguration(PATIENTS_CACHE,
                RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(ttl)
                        .serializeValuesWith(
                                RedisSerializationContext.SerializationPair.fromSerializer(serializer)));
    }
}
