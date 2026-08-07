package com.clinic.visittracker.config;

import com.clinic.visittracker.client.PatientClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Feign / scheduling live here (not on the boot class) so {@code @WebMvcTest}
 * slices don't drag the Feign registrar and the outbox relay into web-layer tests.
 */
@Configuration(proxyBeanMethods = false)
@EnableFeignClients(basePackageClasses = PatientClient.class)
@EnableScheduling
public class AppConfig {
}
