package com.sescam.radiodiagnostics.common.communication;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A stored patient incident (UC-PAT-05 step 6 and A4).
 *
 * @param trackingNumber identifier shown to the patient, e.g. {@code INC-2026-1A2B3C4D}
 * @param staffResponse  answer of the reviewing staff; {@code null} until they respond
 */
public record PatientIncidentDTO(
        String incidentId,
        String trackingNumber,
        String patientId,
        PatientIncidentCategory category,
        LocalDate occurredOn,
        String description,
        LinkedItemType linkedItemType,
        String linkedItemId,
        PatientIncidentStatus status,
        String staffResponse,
        Instant submittedAt,
        Instant updatedAt
) {
}
