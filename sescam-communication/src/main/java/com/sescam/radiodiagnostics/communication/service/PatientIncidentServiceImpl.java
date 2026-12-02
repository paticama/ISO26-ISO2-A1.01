package com.sescam.radiodiagnostics.communication.service;

import com.sescam.radiodiagnostics.common.communication.IncidentFormDataDTO;
import com.sescam.radiodiagnostics.common.communication.InvalidIncidentDataException;
import com.sescam.radiodiagnostics.common.communication.LinkableItemDTO;
import com.sescam.radiodiagnostics.common.communication.LinkedItemNotOwnedException;
import com.sescam.radiodiagnostics.common.communication.PatientCareItemGateway;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentEventPublisher;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentReportedEvent;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentService;
import com.sescam.radiodiagnostics.common.communication.SubmitIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.UnauthorizedIncidentAccessException;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.domain.PatientIncident;
import com.sescam.radiodiagnostics.communication.internal.IncidentRules;
import com.sescam.radiodiagnostics.communication.repository.PatientIncidentRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Realization of UC-PAT-05: Submit Incident Report (C8 sescam-communication v1.1.0).
 */
public class PatientIncidentServiceImpl implements PatientIncidentService {

    private static final int MAX_TRACKING_ATTEMPTS = 5;

    private final PatientIncidentRepository repository;
    private final PatientCareItemGateway careItemGateway;
    private final PatientIncidentEventPublisher eventPublisher;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final IncidentRules rules;
    private final Clock clock;
    private final Supplier<String> shortIds;

    public PatientIncidentServiceImpl(PatientIncidentRepository repository,
                                      PatientCareItemGateway careItemGateway,
                                      PatientIncidentEventPublisher eventPublisher,
                                      AccessControlService accessControlService,
                                      AuditService auditService) {
        this(repository, careItemGateway, eventPublisher, accessControlService, auditService,
                new IncidentRules(), Clock.system(ZoneId.of("Europe/Madrid")));
    }

    public PatientIncidentServiceImpl(PatientIncidentRepository repository,
                                      PatientCareItemGateway careItemGateway,
                                      PatientIncidentEventPublisher eventPublisher,
                                      AccessControlService accessControlService,
                                      AuditService auditService,
                                      IncidentRules rules,
                                      Clock clock) {
        this(repository, careItemGateway, eventPublisher, accessControlService, auditService, rules, clock,
                PatientIncidentServiceImpl::shortId);
    }

    /** Lets tests control the short ids used for incident and tracking numbers. */
    PatientIncidentServiceImpl(PatientIncidentRepository repository,
                               PatientCareItemGateway careItemGateway,
                               PatientIncidentEventPublisher eventPublisher,
                               AccessControlService accessControlService,
                               AuditService auditService,
                               IncidentRules rules,
                               Clock clock,
                               Supplier<String> shortIds) {
        this.repository = Objects.requireNonNull(repository);
        this.careItemGateway = Objects.requireNonNull(careItemGateway);
        this.eventPublisher = Objects.requireNonNull(eventPublisher);
        this.accessControlService = Objects.requireNonNull(accessControlService);
        this.auditService = Objects.requireNonNull(auditService);
        this.rules = Objects.requireNonNull(rules);
        this.clock = Objects.requireNonNull(clock);
        this.shortIds = Objects.requireNonNull(shortIds);
    }

    @Override
    public IncidentFormDataDTO getIncidentFormData(String actorId, String actorRole) {
        checkAccess(actorId, actorRole);
        String patientId = actorId.trim();
        List<LinkableItemDTO> items = careItemGateway.listRecentItems(patientId);
        audit("PATIENT_INCIDENT_FORM_VIEWED", patientId, patientId, "Role: " + actorRole);
        return new IncidentFormDataDTO(List.of(PatientIncidentCategory.values()), items);
    }

    @Override
    public PatientIncidentDTO submitIncident(SubmitIncidentDTO request) {
        Objects.requireNonNull(request, "request");
        checkAccess(request.actorId(), request.actorRole());
        String patientId = request.actorId().trim();

        LocalDate today = LocalDate.now(clock);
        List<String> invalid = rules.invalidFields(request, today);
        if (!invalid.isEmpty()) {
            auditRefusal("PATIENT_INCIDENT_REJECTED", patientId, patientId, "Invalid: " + invalid);
            throw new InvalidIncidentDataException("Invalid incident data: " + invalid, invalid);
        }

        String linkedId = null;
        if (request.hasLinkedItem()) {
            linkedId = request.linkedItemId().trim();
            if (careItemGateway.findPatientItem(patientId, request.linkedItemType(), linkedId).isEmpty()) {
                auditRefusal("PATIENT_INCIDENT_LINK_REJECTED", patientId, patientId,
                        "Linked item not owned: " + request.linkedItemType() + " " + linkedId);
                throw new LinkedItemNotOwnedException("The selected appointment or procedure is not yours.");
            }
        }

        String incidentId = "PIN-" + shortIds.get();
        String trackingNumber = newTrackingNumber(today);
        if (trackingNumber == null) {
            auditRefusal("PATIENT_INCIDENT_SUBMISSION_FAILED", patientId, incidentId,
                    "No free tracking number after " + MAX_TRACKING_ATTEMPTS + " attempts");
            throw new IllegalStateException("Could not generate a unique tracking number.");
        }

        Instant now = clock.instant();
        PatientIncident incident = new PatientIncident(
                incidentId,
                trackingNumber,
                patientId,
                request.category(),
                request.occurredOn(),
                request.description().trim(),
                linkedId == null ? null : request.linkedItemType(),
                linkedId,
                now);

        audit("PATIENT_INCIDENT_SUBMITTED", patientId, incident.getIncidentId(),
                "Category: " + request.category() + ", tracking: " + incident.getTrackingNumber());

        PatientIncident saved;
        try {
            saved = repository.save(incident);
        } catch (RuntimeException ex) {
            auditRefusal("PATIENT_INCIDENT_SUBMISSION_FAILED", patientId, incident.getIncidentId(),
                    "Incident not stored: " + ex.getMessage());
            throw ex;
        }

        PatientIncidentDTO dto = saved.toDTO();
        try {
            eventPublisher.publishIncidentReported(new PatientIncidentReportedEvent(dto.incidentId(),
                    dto.trackingNumber(), dto.patientId(), dto.category(), dto.linkedItemType(),
                    dto.linkedItemId(), dto.submittedAt()));
        } catch (RuntimeException ex) {
            // The incident is stored and audited: the patient gets the tracking number anyway.
            auditRefusal("PATIENT_INCIDENT_EVENT_FAILED", patientId, dto.incidentId(),
                    "Incident stored; reviewing staff not notified: " + ex.getMessage());
        }
        return dto;
    }

    /** A tracking number no stored incident uses, or null after {@value #MAX_TRACKING_ATTEMPTS} clashes. */
    private String newTrackingNumber(LocalDate today) {
        for (int attempt = 0; attempt < MAX_TRACKING_ATTEMPTS; attempt++) {
            String candidate = "INC-" + today.getYear() + "-" + shortIds.get();
            if (!repository.existsByTrackingNumber(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    @Override
    public List<PatientIncidentDTO> listMyIncidents(String actorId, String actorRole) {
        checkAccess(actorId, actorRole);
        String patientId = actorId.trim();
        List<PatientIncidentDTO> result = repository.findByPatientId(patientId).stream()
                .map(PatientIncident::toDTO)
                .toList();
        audit("PATIENT_INCIDENTS_VIEWED", patientId, patientId, "Count: " + result.size());
        return result;
    }

    private void checkAccess(String actorId, String actorRole) {
        if (isBlank(actorId) || !accessControlService.canReportOwnIncidents(actorId, actorRole)) {
            auditRefusal("PATIENT_INCIDENT_ACCESS_DENIED", actorId, isBlank(actorId) ? null : actorId.trim(),
                    "Role: " + actorRole);
            throw new UnauthorizedIncidentAccessException(
                    "Role '" + actorRole + "' may not use the patient incident area.");
        }
    }

    /** Mandatory audit: if it cannot be recorded, the request fails before anything is stored or returned. */
    private void audit(String action, String actorId, String resourceKey, String details) {
        auditService.recordEvent(new AuditEventDTO(action, isBlank(actorId) ? "UNKNOWN" : actorId, resourceKey,
                null, null, details, clock.instant()));
    }

    /** Best-effort audit of a refusal or failure: a failing audit store does not hide the original error. */
    private void auditRefusal(String action, String actorId, String resourceKey, String details) {
        try {
            audit(action, actorId, resourceKey, details);
        } catch (RuntimeException ex) {
            // best effort
        }
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
