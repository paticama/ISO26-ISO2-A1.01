package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.orders.PeriodicOrderDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillanceService;
import com.sescam.radiodiagnostics.common.orders.UpcomingFollowUpDTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API for UC-PHY-02: Order Periodic Follow-up Surveillance Procedure.
 */
@RestController
@RequestMapping("/api/v1/orders/surveillance-plans")
public class SurveillanceRestController {

    private final SurveillanceService surveillanceService;

    public SurveillanceRestController(SurveillanceService surveillanceService) {
        this.surveillanceService = surveillanceService;
    }

    /** Step 2: examination types eligible for periodic surveillance. */
    @GetMapping("/eligible-exam-types")
    public ResponseEntity<List<ExamTypeDTO>> listEligibleExamTypes(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(surveillanceService.listEligibleExamTypes(actorId, actorRole));
    }

    /**
     * Steps 5-8 and 3a. To override a safety alert the client sends the same payload again with
     * {@code overrideJustification} and the acknowledged constraint ids, as in UC-PHY-01.
     */
    @PostMapping
    public ResponseEntity<SurveillancePlanDTO> createPlan(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @RequestBody SurveillancePlanPayload payload) {
        PeriodicOrderDTO request = new PeriodicOrderDTO(payload.patientId(), payload.examTypeCode(),
                payload.surveillanceProtocol(), payload.clinicalIndication(), payload.clinicalJustification(),
                payload.priority(), payload.recurrenceInterval(),
                payload.occurrences() == null ? 0 : payload.occurrences(), payload.sourceReportId(),
                payload.baselineOrderId(), payload.overrideJustification(), payload.acknowledgedConstraintIds(),
                actorId, actorRole);
        return ResponseEntity.status(HttpStatus.CREATED).body(surveillanceService.createSurveillancePlan(request));
    }

    /** Follow-ups of the physician's plans due within the next {@code days} days (reminder, issue #20). */
    @GetMapping("/upcoming")
    public ResponseEntity<List<UpcomingFollowUpDTO>> listUpcoming(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @RequestParam(value = "days", defaultValue = "30") int days) {
        return ResponseEntity.ok(surveillanceService.listUpcomingFollowUps(days, actorId, actorRole));
    }

    /** Step 8: the plan and its roadmap of follow-ups. */
    @GetMapping("/{planId}")
    public ResponseEntity<SurveillancePlanDTO> getPlan(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @PathVariable("planId") String planId) {
        return ResponseEntity.ok(surveillanceService.getSurveillancePlan(planId, actorId, actorRole));
    }

    /** Request body: the actor comes from the headers, never from the body. */
    public record SurveillancePlanPayload(
            String patientId,
            String examTypeCode,
            String surveillanceProtocol,
            String clinicalIndication,
            String clinicalJustification,
            PriorityLevel priority,
            RecurrenceInterval recurrenceInterval,
            Integer occurrences,
            String sourceReportId,
            String baselineOrderId,
            String overrideJustification,
            List<String> acknowledgedConstraintIds
    ) {
    }
}
