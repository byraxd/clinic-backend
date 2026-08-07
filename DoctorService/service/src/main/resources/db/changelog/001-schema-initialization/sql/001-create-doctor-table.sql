--liquibase formatted sql

--changeset doctor-service:001-create-doctor-table
CREATE TABLE doctor (
    id             BIGSERIAL PRIMARY KEY,
    first_name     VARCHAR(100) NOT NULL,
    last_name      VARCHAR(100) NOT NULL,
    specialization VARCHAR(100) NOT NULL,
    email          VARCHAR(255) NOT NULL,
    phone          VARCHAR(32),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_doctor_email UNIQUE (email)
);

CREATE INDEX idx_doctor_last_name ON doctor (last_name);
--rollback DROP TABLE doctor;
