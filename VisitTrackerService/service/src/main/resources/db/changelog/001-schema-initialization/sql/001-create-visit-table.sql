CREATE TABLE visit (
    id          BIGSERIAL PRIMARY KEY,
    patient_id  BIGINT       NOT NULL,
    doctor_name VARCHAR(255) NOT NULL,
    start_time  TIMESTAMPTZ  NOT NULL,
    end_time    TIMESTAMPTZ  NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    reason      VARCHAR(2000),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_visit_status CHECK (status IN ('SCHEDULED', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT chk_visit_time_range CHECK (end_time > start_time)
);

-- overlap check + patientId filter
CREATE INDEX idx_visit_patient_start_end ON visit (patient_id, start_time, end_time);

-- list filters
CREATE INDEX idx_visit_status ON visit (status);
CREATE INDEX idx_visit_start_time ON visit (start_time);
