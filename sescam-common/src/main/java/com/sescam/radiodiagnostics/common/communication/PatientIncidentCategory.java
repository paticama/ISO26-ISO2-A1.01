package com.sescam.radiodiagnostics.common.communication;

/**
 * What a patient incident is about (UC-PAT-05, FR-PAT-14).
 *
 * <p>These are the patient's categories. The clinical incident types logged by staff during an examination
 * ({@code common.diagnostics.IncidentType}, UC-PHY-05) are a separate list: see open decision #1 of PLAN18-11 §9.
 */
public enum PatientIncidentCategory {
    SCHEDULING,
    WAITING_TIME,
    FACILITIES,
    CARE_RECEIVED,
    /** A2: the client shows the emergency warning before the patient can submit it. */
    CLINICAL_CONCERN
}
