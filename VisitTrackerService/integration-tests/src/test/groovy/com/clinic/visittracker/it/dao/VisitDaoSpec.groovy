package com.clinic.visittracker.it.dao

import com.clinic.visittracker.dao.VisitDao
import com.clinic.visittracker.dao.VisitSearchCriteria
import com.clinic.visittracker.entity.Visit
import com.clinic.visittracker.entity.VisitStatus
import com.clinic.visittracker.it.BaseSpecification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate

import java.time.Instant

class VisitDaoSpec extends BaseSpecification {

    @Autowired
    VisitDao visitDao

    @Autowired
    TransactionTemplate transactionTemplate

    // ---------- insert / read ----------

    def 'insert and findById round-trip preserves UTC instants'() {
        given:
        def visit = Visit.builder()
                .patientId(45L).doctorName('Dr. House')
                .startTime(Instant.parse('2026-09-01T10:00:00Z'))
                .endTime(Instant.parse('2026-09-01T10:30:00Z'))
                .status(VisitStatus.SCHEDULED).reason('checkup')
                .createdAt(Instant.parse('2026-08-01T00:00:00Z'))
                .updatedAt(Instant.parse('2026-08-01T00:00:00Z'))
                .build()

        when:
        def id = visitDao.insert(visit).id
        def loaded = visitDao.findById(id)

        then:
        loaded.present
        with(loaded.get()) {
            patientId == 45L
            doctorName == 'Dr. House'
            startTime == Instant.parse('2026-09-01T10:00:00Z')
            endTime == Instant.parse('2026-09-01T10:30:00Z')
            status == VisitStatus.SCHEDULED
            reason == 'checkup'
        }
    }

    def 'findById returns empty for a missing id'() {
        expect:
        visitDao.findById(999_999L).isEmpty()
    }

    def 'updateStatus persists the new status'() {
        given:
        def id = databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        when:
        visitDao.updateStatus(id, VisitStatus.COMPLETED, Instant.now())

        then:
        databaseHelper.visitStatus(id) == 'COMPLETED'
    }

    // ---------- overlap semantics (SQL-level) ----------

    def 'overlap detection: #description'() {
        given: 'existing visit 10:00-10:30 UTC'
        databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        expect:
        inTx {
            visitDao.hasOverlappingVisitForUpdate(45L,
                    Instant.parse(start), Instant.parse(end))
        } == expected

        where:
        description                                   | start                  | end                    | expected
        'identical window overlaps'                   | '2026-09-01T10:00:00Z' | '2026-09-01T10:30:00Z' | true
        'partial tail overlap'                        | '2026-09-01T10:15:00Z' | '2026-09-01T10:45:00Z' | true
        'fully containing window overlaps'            | '2026-09-01T09:00:00Z' | '2026-09-01T11:00:00Z' | true
        'adjacent after (start == existing end)'      | '2026-09-01T10:30:00Z' | '2026-09-01T11:00:00Z' | false
        'adjacent before (end == existing start)'     | '2026-09-01T09:30:00Z' | '2026-09-01T10:00:00Z' | false
        'disjoint window'                             | '2026-09-01T12:00:00Z' | '2026-09-01T12:30:00Z' | false
    }

    def 'overlap check is scoped to the patient'() {
        given:
        databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00')

        expect: 'another patient can book the same window'
        !inTx { visitDao.hasOverlappingVisitForUpdate(46L,
                Instant.parse('2026-09-01T10:00:00Z'), Instant.parse('2026-09-01T10:30:00Z')) }
    }

    def 'cancelled visits do not block the window'() {
        given:
        databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00', 'CANCELLED')

        expect:
        !inTx { visitDao.hasOverlappingVisitForUpdate(45L,
                Instant.parse('2026-09-01T10:00:00Z'), Instant.parse('2026-09-01T10:30:00Z')) }
    }

    // ---------- pagination + filters: count and page share one WHERE builder ----------

    def 'count and page agree for every filter combination'() {
        given:
        databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00', 'SCHEDULED')
        databaseHelper.insertVisitUtc(45L, 'Dr. House', '2026-09-02T10:00:00', '2026-09-02T10:30:00', 'COMPLETED')
        databaseHelper.insertVisitUtc(45L, 'Dr. Wilson', '2026-09-03T10:00:00', '2026-09-03T10:30:00', 'SCHEDULED')
        databaseHelper.insertVisitUtc(46L, 'Dr. House', '2026-09-01T10:00:00', '2026-09-01T10:30:00', 'SCHEDULED')

        expect:
        visitDao.count(criteria) == expectedTotal
        visitDao.findPage(criteria, 0, 10).size() == expectedTotal

        where:
        criteria                                                                       | expectedTotal
        new VisitSearchCriteria(null, null, null, null)                                | 4
        new VisitSearchCriteria(45L, null, null, null)                                 | 3
        new VisitSearchCriteria(null, VisitStatus.SCHEDULED, null, null)               | 3
        new VisitSearchCriteria(45L, VisitStatus.SCHEDULED, null, null)                | 2
        new VisitSearchCriteria(null, null, Instant.parse('2026-09-02T00:00:00Z'), null) | 2
        new VisitSearchCriteria(null, null, null, Instant.parse('2026-09-02T23:59:59Z')) | 3
        new VisitSearchCriteria(45L, VisitStatus.SCHEDULED,
                Instant.parse('2026-09-02T00:00:00Z'), Instant.parse('2026-09-04T00:00:00Z')) | 1
    }

    def 'page slicing is ordered by start_time desc and respects limit/offset'() {
        given:
        def ids = (1..5).collect {
            databaseHelper.insertVisitUtc(45L, 'Dr. House',
                    "2026-09-0${it}T10:00:00", "2026-09-0${it}T10:30:00")
        }

        when:
        def firstPage = visitDao.findPage(new VisitSearchCriteria(45L, null, null, null), 0, 2)
        def secondPage = visitDao.findPage(new VisitSearchCriteria(45L, null, null, null), 1, 2)

        then: 'newest first'
        firstPage*.id == [ids[4], ids[3]]
        secondPage*.id == [ids[2], ids[1]]
    }

    private <T> T inTx(Closure<T> work) {
        transactionTemplate.execute { status -> work.call() }
    }
}
