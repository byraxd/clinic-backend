package com.clinic.doctorservice.config;

import com.clinic.doctorservice.service.dto.DoctorDto;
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
 * Cache-aside on get-by-id: {@code @Cacheable} reads through the "doctors" cache,
 * update/delete evict. TTL 10 minutes.
 */
@Configuration
@EnableCaching
public class CacheConfig {

    public static final String DOCTORS_CACHE = "doctors";

    @Bean
    public RedisCacheManagerBuilderCustomizer doctorsCacheCustomizer(
            @Value("${app.cache.doctor-ttl:10m}") Duration ttl) {
        JsonMapper mapper = JsonMapper.builder()
                .addModule(new JavaTimeModule())
                .build();
        Jackson2JsonRedisSerializer<DoctorDto> serializer =
                new Jackson2JsonRedisSerializer<>(mapper, DoctorDto.class);
        return builder -> builder.withCacheConfiguration(DOCTORS_CACHE,
                RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(ttl)
                        .serializeValuesWith(
                                RedisSerializationContext.SerializationPair.fromSerializer(serializer)));
    }
}
