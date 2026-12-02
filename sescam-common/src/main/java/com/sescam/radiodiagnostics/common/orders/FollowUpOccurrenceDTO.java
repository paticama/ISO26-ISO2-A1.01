package com.sescam.radiodiagnostics.common.orders;

import java.time.LocalDate;

/**
 * One future follow-up of a surveillance plan: the scheduling requirement queued for admissions.
 *
 * @param sequence 1 for the first follow-up, 2 for the second, ...
 * @param dueDate  date the examination is due (plan start + sequence x interval)
 */
public record FollowUpOccurrenceDTO(
        int sequence,
        LocalDate dueDate,
        FollowUpStatus status
) {
}
