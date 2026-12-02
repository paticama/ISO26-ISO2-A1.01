package com.sescam.radiodiagnostics.common.communication;

/** Review status of a patient incident (UC-PAT-05 A4). A new incident is always {@link #RECEIVED}. */
public enum PatientIncidentStatus {
    RECEIVED,
    IN_REVIEW,
    CLOSED
}
