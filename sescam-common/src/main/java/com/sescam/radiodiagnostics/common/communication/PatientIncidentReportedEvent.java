package com.sescam.radiodiagnostics.common.communication;

import java.time.Instant;

/** Published when a patient incident is stored, so the reviewing staff can see it (UC-PAT-05 postcondition 2). */
public record PatientIncidentReportedEvent(
        String incidentId,
        String trackingNumber,
        String patientId,
        PatientIncidentCategory category,
        LinkedItemType linkedItemType,
        String linkedItemId,
        Instant submittedAt
) {
    /** A clinical concern should be forwarded to the responsible physician (operational assumption of the spec). */
    public boolean isClinicalConcern() {
        return category == PatientIncidentCategory.CLINICAL_CONCERN;
    }
}
