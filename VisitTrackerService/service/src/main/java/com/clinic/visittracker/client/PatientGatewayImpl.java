package com.clinic.visittracker.client;

import com.clinic.visittracker.client.dto.PatientResponse;
import com.clinic.visittracker.exception.PatientNotFoundException;
import com.clinic.visittracker.exception.PatientServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class PatientGatewayImpl implements PatientGateway {

    private final ResilientPatientClient resilientPatientClient;

    @Override
    public void ensurePatientExists(long patientId) {
        Optional<PatientResponse> patient;
        try {
            patient = resilientPatientClient.findPatient(patientId).join();
        } catch (RuntimeException e) {
            // CompletionException (feign errors, TimeoutException) or CallNotPermittedException
            // when the circuit is open — either way: fail fast with 503, never hang.
            log.warn("Patient service call failed for patient {}: {}", patientId, rootMessage(e));
            throw new PatientServiceUnavailableException(
                    "Patient service is unavailable, cannot verify patient " + patientId
                            + "; please retry later", e);
        }
        if (patient.isEmpty()) {
            throw new PatientNotFoundException(patientId);
        }
    }

    private static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }
}
