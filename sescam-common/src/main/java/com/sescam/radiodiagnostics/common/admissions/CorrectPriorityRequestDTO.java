package com.sescam.radiodiagnostics.common.admissions;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

/** Request for an authorized priority correction of a waitlist entry (UC-AAD-03 step 4, A3). Reason is mandatory. */
public record CorrectPriorityRequestDTO(
        String entryId,
        PriorityLevel newPriority,
        long expectedVersion,
        String reason,
        String actorId,
        String actorRole
) {
}
