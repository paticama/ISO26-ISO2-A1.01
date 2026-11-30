package com.sescam.radiodiagnostics.common.admissions;

/** Request to change an appointment's operational worklist status using optimistic locking. */
public record UpdateWorklistStatusRequestDTO(
        String bookingId,
        WorklistStatus status,
        long expectedVersion,
        String reason,
        String actorId,
        String actorRole
) {
}
