package com.clinic.doctorservice.it.util

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.core.simple.SimpleJdbcInsert

import javax.sql.DataSource

/**
 * Single point of direct DB access for integration tests. Not a Spring bean —
 * constructed per test by BaseSpecification.
 */
class DatabaseHelper {

    private final JdbcClient jdbc
    private final SimpleJdbcInsert doctorInsert

    DatabaseHelper(DataSource dataSource) {
        jdbc = JdbcClient.create(dataSource)
        doctorInsert = new SimpleJdbcInsert(new JdbcTemplate(dataSource))
                .withTableName("doctor")
                .usingColumns("first_name", "last_name", "specialization", "email", "phone")
                .usingGeneratedKeyColumns("id")
    }

    void cleanDatabase() {
        // child-free schema: order only matters for future FKs
        jdbc.sql("DELETE FROM doctor").update()
    }

    long insertDoctor(String firstName, String lastName, String email, String specialization = "Cardiology") {
        doctorInsert.executeAndReturnKey([
                first_name    : firstName,
                last_name     : lastName,
                specialization: specialization,
                email         : email,
                phone         : "+380501112233",
        ]).longValue()
    }

    long doctorCount() {
        jdbc.sql("SELECT COUNT(*) FROM doctor").query(Long).single()
    }

    String firstName(long doctorId) {
        jdbc.sql("SELECT first_name FROM doctor WHERE id = :id")
                .param("id", doctorId)
                .query(String)
                .single()
    }

    void setFirstNameDirectly(long doctorId, String firstName) {
        jdbc.sql("UPDATE doctor SET first_name = :firstName WHERE id = :id")
                .param("firstName", firstName)
                .param("id", doctorId)
                .update()
    }
}
