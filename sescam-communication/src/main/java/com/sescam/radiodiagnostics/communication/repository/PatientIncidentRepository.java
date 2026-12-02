package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.PatientIncident;

import java.util.List;

public interface PatientIncidentRepository {

    /** Stores a new incident; a duplicate incident id throws {@link IllegalStateException}. */
    PatientIncident save(PatientIncident incident);

    /** The patient's incidents, most recent first. */
    List<PatientIncident> findByPatientId(String patientId);

    long count();
}
