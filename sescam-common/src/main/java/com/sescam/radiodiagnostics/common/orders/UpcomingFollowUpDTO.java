package com.sescam.radiodiagnostics.common.orders;

import java.time.LocalDate;

/**
 * A queued follow-up whose due date falls inside the requested window, so the physician (or C8 notifications)
 * can be reminded that the surveillance window approaches (issue #20).
 */
public record UpcomingFollowUpDTO(
        String planId,
        String planNumber,
        String patientId,
        String examTypeCode,
        String surveillanceProtocol,
        int sequence,
        LocalDate dueDate
) {
}
