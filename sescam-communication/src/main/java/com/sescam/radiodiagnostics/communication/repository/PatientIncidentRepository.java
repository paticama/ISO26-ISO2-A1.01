package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.PatientIncident;

import java.util.List;

public interface PatientIncidentRepository {

    /** Stores a new incident; a duplicate incident id or tracking number throws {@link IllegalStateException}. */
    PatientIncident save(PatientIncident incident);

    /** Whether an incident with this tracking number is already stored. */
    boolean existsByTrackingNumber(String trackingNumber);

    /** The patient's incidents, most recent first. */
    List<PatientIncident> findByPatientId(String patientId);

    long count();
}
