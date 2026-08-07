package com.clinic.patientservice.it.dao

import com.clinic.patientservice.dao.ProcessedEventDao
import com.clinic.patientservice.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired

class ProcessedEventDaoSpec extends BaseSpecification {

    @Autowired
    ProcessedEventDao processedEventDao

    def "markProcessed claims an event exactly once"() {
        given:
        def eventId = UUID.randomUUID()

        expect:
        processedEventDao.markProcessed(eventId)
        !processedEventDao.markProcessed(eventId)
        databaseHelper.processedEventCount() == 1
    }

    def "distinct event ids are claimed independently"() {
        expect:
        processedEventDao.markProcessed(UUID.randomUUID())
        processedEventDao.markProcessed(UUID.randomUUID())
        databaseHelper.processedEventCount() == 2
    }
}
