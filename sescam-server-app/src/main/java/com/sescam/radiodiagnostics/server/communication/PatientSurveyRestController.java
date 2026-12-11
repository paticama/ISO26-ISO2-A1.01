package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

/** REST boundary for UC-PAT-06; actor identity is taken exclusively from trusted request headers. */
@RestController
@RequestMapping("/api/v1/patient-surveys")
public class PatientSurveyRestController {
    private final SurveyService service;
    public PatientSurveyRestController(SurveyService service) { this.service = service; }

    @GetMapping
    public List<SurveyProcedureDTO> pending(@RequestHeader(value="X-Actor-Id", defaultValue="") String actorId,
            @RequestHeader(value="X-Actor-Role", defaultValue="") String actorRole) {
        return service.listPendingSurveys(actorId, actorRole);
    }
    @GetMapping("/{procedureId}/questionnaire")
    public SurveyQuestionnaireDTO questionnaire(@PathVariable("procedureId") String procedureId,
            @RequestHeader(value="X-Actor-Id", defaultValue="") String actorId,
            @RequestHeader(value="X-Actor-Role", defaultValue="") String actorRole) {
        return service.getQuestionnaire(procedureId, actorId, actorRole);
    }
    @PostMapping
    public ResponseEntity<SurveyResponseDTO> submit(@RequestBody SurveyPayload payload,
            @RequestHeader(value="X-Actor-Id", defaultValue="") String actorId,
            @RequestHeader(value="X-Actor-Role", defaultValue="") String actorRole) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.submitSurvey(
                new SubmitSurveyDTO(payload.procedureId(), payload.ratings(), payload.comment(), actorId, actorRole)));
    }
    @GetMapping("/aggregates")
    public SurveyAggregateDTO aggregates(@RequestHeader(value="X-Actor-Id", defaultValue="") String actorId,
            @RequestHeader(value="X-Actor-Role", defaultValue="") String actorRole) {
        return service.getAggregatedResults(actorId, actorRole);
    }
    public record SurveyPayload(String procedureId, Map<String, Integer> ratings, String comment) { }
}
