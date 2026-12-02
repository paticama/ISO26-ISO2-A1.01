package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.IncidentFormDataDTO;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentService;
import com.sescam.radiodiagnostics.common.communication.SubmitIncidentDTO;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * REST boundary of UC-PAT-05: Submit Incident Report. The actor comes from the headers, never from the body.
 */
@RestController
@RequestMapping("/api/v1/patient-incidents")
public class PatientIncidentRestController {

    private final PatientIncidentService incidentService;

    public PatientIncidentRestController(PatientIncidentService incidentService) {
        this.incidentService = incidentService;
    }

    public record SubmitIncidentPayload(
            PatientIncidentCategory category,
            LocalDate occurredOn,
            String description,
            LinkedItemType linkedItemType,
            String linkedItemId,
            Boolean emergencyNoticeAcknowledged) {
    }

    @GetMapping("/form-data")
    public IncidentFormDataDTO formData(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return incidentService.getIncidentFormData(actorId, actorRole);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PatientIncidentDTO submit(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @RequestBody SubmitIncidentPayload payload) {
        return incidentService.submitIncident(new SubmitIncidentDTO(
                payload.category(), payload.occurredOn(), payload.description(),
                payload.linkedItemType(), payload.linkedItemId(),
                Boolean.TRUE.equals(payload.emergencyNoticeAcknowledged()), actorId, actorRole));
    }

    @GetMapping("/mine")
    public List<PatientIncidentDTO> mine(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return incidentService.listMyIncidents(actorId, actorRole);
    }
}
