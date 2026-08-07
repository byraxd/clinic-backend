package com.clinic.doctorservice.it

import com.clinic.doctorservice.DoctorServiceApplication
import com.clinic.doctorservice.config.CacheConfig
import com.clinic.doctorservice.it.util.DatabaseHelper
import com.clinic.doctorservice.it.config.PostgresContainerInitializer
import com.clinic.doctorservice.it.config.RedisContainerInitializer
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.cache.CacheManager
import org.springframework.context.annotation.Import
import spock.lang.Specification

import javax.sql.DataSource

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT

@SpringBootTest(classes = DoctorServiceApplication, webEnvironment = RANDOM_PORT)
@Import([PostgresContainerInitializer, RedisContainerInitializer])
abstract class BaseSpecification extends Specification {

    @Autowired
    DataSource dataSource

    @Autowired
    CacheManager cacheManager

    DatabaseHelper databaseHelper

    def setup() {
        databaseHelper = new DatabaseHelper(dataSource)
        databaseHelper.cleanDatabase()
        cacheManager.getCache(CacheConfig.DOCTORS_CACHE)?.clear()
    }
}
