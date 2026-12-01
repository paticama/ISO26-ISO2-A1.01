package com.sescam.radiodiagnostics.common.admissions;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.Instant;

/**
 * One audited priority correction of a waitlist entry (UC-AAD-03 A3): original value, new value, reason,
 * actor and timestamp. {@code previousPriority} is null when the entry was INCOMPLETE (A2).
 */
public record PriorityCorrectionDTO(
        PriorityLevel previousPriority,
        PriorityLevel newPriority,
        String reason,
        String correctedBy,
        Instant correctedAt
) {
}
