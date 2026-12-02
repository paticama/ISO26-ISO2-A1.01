package com.sescam.radiodiagnostics.common.admissions;

/**
 * Request to confirm, remove or transfer one waitlist entry (UC-AAD-03).
 *
 * @param expectedVersion version the client last saw; a different current version means stale data
 * @param reason          mandatory for removal, ignored by confirm and transfer
 */
public record WaitlistActionRequestDTO(
        String entryId,
        long expectedVersion,
        String reason,
        String actorId,
        String actorRole
) {
}
