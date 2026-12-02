package com.sescam.radiodiagnostics.common.orders;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Event published by C4 for each follow-up of a new surveillance plan (postcondition 2 of UC-PHY-02). It is the
 * scheduling requirement admissions (C5, waitlist of UC-AAD-03) queues; it carries no clinical text.
 */
public record FollowUpQueuedEvent(
        String planId,
        String planNumber,
        int sequence,
        String patientId,
        String examTypeCode,
        PriorityLevel priority,
        boolean requiresContrast,
        LocalDate dueDate,
        Instant occurredAt
) {
}
