package com.clinic.patientservice.it.util

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.core.simple.SimpleJdbcInsert

import javax.sql.DataSource
import java.time.LocalDate

/**
 * Single point of direct DB access for integration tests. Not a Spring bean —
 * constructed per test by BaseSpecification.
 */
class DatabaseHelper {

    private final JdbcClient jdbc
    private final SimpleJdbcInsert patientInsert

    DatabaseHelper(DataSource dataSource) {
        jdbc = JdbcClient.create(dataSource)
        patientInsert = new SimpleJdbcInsert(new JdbcTemplate(dataSource))
                .withTableName("patient")
                .usingColumns("first_name", "last_name", "date_of_birth", "email", "phone")
                .usingGeneratedKeyColumns("id")
    }

    void cleanDatabase() {
        // child-free schema: order only matters for future FKs
        jdbc.sql("DELETE FROM processed_event").update()
        jdbc.sql("DELETE FROM patient").update()
    }

    long insertPatient(String firstName, String lastName, String email) {
        patientInsert.executeAndReturnKey([
                first_name   : firstName,
                last_name    : lastName,
                date_of_birth: LocalDate.parse("1990-05-01"),
                email        : email,
                phone        : "+380501112233",
        ]).longValue()
    }

    long patientCount() {
        jdbc.sql("SELECT COUNT(*) FROM patient").query(Long).single()
    }

    long processedEventCount() {
        jdbc.sql("SELECT COUNT(*) FROM processed_event").query(Long).single()
    }

    LocalDate lastVisitDate(long patientId) {
        // .list()[0] instead of .single(): the mapped value may legitimately be null
        jdbc.sql("SELECT last_visit_date FROM patient WHERE id = :id")
                .param("id", patientId)
                .query((rs, i) -> rs.getObject("last_visit_date", LocalDate))
                .list()[0]
    }

    String firstName(long patientId) {
        jdbc.sql("SELECT first_name FROM patient WHERE id = :id")
                .param("id", patientId)
                .query(String)
                .single()
    }

    void setFirstNameDirectly(long patientId, String firstName) {
        jdbc.sql("UPDATE patient SET first_name = :firstName WHERE id = :id")
                .param("firstName", firstName)
                .param("id", patientId)
                .update()
    }

    void setLastVisitDateDirectly(long patientId, LocalDate date) {
        jdbc.sql("UPDATE patient SET last_visit_date = :date WHERE id = :id")
                .param("date", date)
                .param("id", patientId)
                .update()
    }
}
