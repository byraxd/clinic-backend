package com.clinic.visittracker.client;

/** Service-facing view of PatientService: existence checks with resilience applied. */
public interface PatientGateway {

    /**
     * Verifies the patient exists.
     *
     * @throws com.clinic.visittracker.exception.PatientNotFoundException           when PatientService returns 404
     * @throws com.clinic.visittracker.exception.PatientServiceUnavailableException when PatientService is
     *                                                                              unreachable, times out, or the circuit is open
     */
    void ensurePatientExists(long patientId);
}
