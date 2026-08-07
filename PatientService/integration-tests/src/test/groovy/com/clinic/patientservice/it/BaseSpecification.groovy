package com.clinic.patientservice.it

import com.clinic.patientservice.PatientServiceApplication
import com.clinic.patientservice.config.CacheConfig
import com.clinic.patientservice.it.util.DatabaseHelper
import com.clinic.patientservice.it.config.PostgresContainerInitializer
import com.clinic.patientservice.it.config.RabbitMQContainerInitializer
import com.clinic.patientservice.it.config.RedisContainerInitializer
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.cache.CacheManager
import org.springframework.context.annotation.Import
import spock.lang.Specification

import javax.sql.DataSource

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT

@SpringBootTest(classes = PatientServiceApplication, webEnvironment = RANDOM_PORT)
@Import([PostgresContainerInitializer, RedisContainerInitializer, RabbitMQContainerInitializer])
abstract class BaseSpecification extends Specification {

    @Autowired
    DataSource dataSource

    @Autowired
    CacheManager cacheManager

    DatabaseHelper databaseHelper

    def setup() {
        databaseHelper = new DatabaseHelper(dataSource)
        databaseHelper.cleanDatabase()
        cacheManager.getCache(CacheConfig.PATIENTS_CACHE)?.clear()
    }
}
