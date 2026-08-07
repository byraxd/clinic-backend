--liquibase formatted sql

--changeset patient-service:002-create-processed-event-table
CREATE TABLE processed_event (
    event_id     UUID        PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
--rollback DROP TABLE processed_event;
