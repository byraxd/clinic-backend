--liquibase formatted sql

--changeset patient-service:001-create-patient-table
CREATE TABLE patient (
    id              BIGSERIAL PRIMARY KEY,
    first_name      VARCHAR(100) NOT NULL,
    last_name       VARCHAR(100) NOT NULL,
    date_of_birth   DATE         NOT NULL,
    email           VARCHAR(255) NOT NULL,
    phone           VARCHAR(32),
    last_visit_date DATE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_patient_email UNIQUE (email)
);

CREATE INDEX idx_patient_last_name ON patient (last_name);
--rollback DROP TABLE patient;
