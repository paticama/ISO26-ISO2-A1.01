package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;

import java.util.List;

/**
 * Public service contract of C4 (sescam-orders) realizing UC-PHY-02: Order Periodic Follow-up Surveillance
 * Procedure. Every method checks that the actor may order procedures and records an audit entry (NFR-11).
 */
public interface SurveillanceService {

    /**
     * Step 2: the active examination types flagged as eligible for periodic surveillance.
     *
     * @throws UnauthorizedOrderAccessException if the actor may not order procedures
     */
    List<ExamTypeDTO> listEligibleExamTypes(String actorId, String actorRole);

    /**
     * Steps 5-8: validates the plan, verifies the patient safety constraints (include, same rules and override as
     * UC-PHY-01), stores the plan, computes the due date of every follow-up and publishes one
     * {@link FollowUpQueuedEvent} per follow-up.
     *
     * @throws UnauthorizedOrderAccessException     if the actor may not order procedures
     * @throws InvalidOrderDataException            if mandatory data is missing or the recurrence is out of range
     * @throws com.sescam.radiodiagnostics.common.catalogue.ExamTypeNotFoundException if the examination type does
     *                                              not exist or is inactive
     * @throws IneligibleSurveillanceExamException  if the examination type is not eligible for surveillance (3a)
     * @throws SafetyAlertException                 if a safety constraint is detected and no override was supplied
     */
    SurveillancePlanDTO createSurveillancePlan(PeriodicOrderDTO request);

    /**
     * One plan prescribed by the actor, with its roadmap of follow-ups.
     *
     * @throws SurveillancePlanNotFoundException if it does not exist or belongs to another physician
     */
    SurveillancePlanDTO getSurveillancePlan(String planId, String actorId, String actorRole);

    /**
     * Queued follow-ups of the actor's plans due within the next {@code daysAhead} days (0 to 365), earliest first.
     *
     * @throws InvalidOrderDataException if {@code daysAhead} is out of range
     */
    List<UpcomingFollowUpDTO> listUpcomingFollowUps(int daysAhead, String actorId, String actorRole);
}
