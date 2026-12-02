package com.sescam.radiodiagnostics.common.admissions;

import java.time.Instant;

/**
 * A pending request that was NOT added to the waitlist (UC-AAD-03 step 2).
 *
 * @param code            {@link WaitlistErrorCode#DUPLICATE_WAITLIST_ENTRY} (A1) or
 *                        {@link WaitlistErrorCode#INVALID_WAITLIST_DATA} (patient or examination not valid)
 * @param existingEntryId for A1, the active entry that already covers this patient and examination
 */
public record WaitlistIntakeIssueDTO(
        String orderId,
        String patientId,
        WaitlistErrorCode code,
        String existingEntryId,
        Instant detectedAt
) {
}
