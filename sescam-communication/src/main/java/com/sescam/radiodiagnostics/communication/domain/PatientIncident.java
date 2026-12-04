package com.sescam.radiodiagnostics.communication.domain;

import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * A patient incident report (UC-PAT-05). Created as RECEIVED with no staff response.
 */
public class PatientIncident {

    private final String incidentId;
    private final String trackingNumber;
    private final String patientId;
    private final PatientIncidentCategory category;
    private final LocalDate occurredOn;
    private final String description;
    private final LinkedItemType linkedItemType;
    private final String linkedItemId;
    // Status changes (IN_REVIEW, CLOSED, staff response) come with the staff review use case, which is not in
    // the plan yet; until then these fields never change after creation.
    private final PatientIncidentStatus status;
    private final String staffResponse;
    private final Instant submittedAt;
    private final Instant updatedAt;

    public PatientIncident(String incidentId, String trackingNumber, String patientId,
                           PatientIncidentCategory category, LocalDate occurredOn, String description,
                           LinkedItemType linkedItemType, String linkedItemId, Instant now) {
        this.incidentId = Objects.requireNonNull(incidentId);
        this.trackingNumber = Objects.requireNonNull(trackingNumber);
        this.patientId = Objects.requireNonNull(patientId);
        this.category = Objects.requireNonNull(category);
        this.occurredOn = Objects.requireNonNull(occurredOn);
        this.description = Objects.requireNonNull(description);
        this.linkedItemType = linkedItemType;
        this.linkedItemId = linkedItemId;
        this.status = PatientIncidentStatus.RECEIVED;
        this.staffResponse = null;
        this.submittedAt = Objects.requireNonNull(now);
        this.updatedAt = now;
    }

    public String getIncidentId() {
        return incidentId;
    }

    public String getTrackingNumber() {
        return trackingNumber;
    }

    public String getPatientId() {
        return patientId;
    }

    public PatientIncidentStatus getStatus() {
        return status;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public PatientIncidentDTO toDTO() {
        return new PatientIncidentDTO(incidentId, trackingNumber, patientId, category, occurredOn, description,
                linkedItemType, linkedItemId, status, staffResponse, submittedAt, updatedAt);
    }
}
