package com.sescam.radiodiagnostics.common.admissions;

/** Request to update a worklist entry using the worklist version for optimistic locking. */
public record UpdateWorklistStatusRequestDTO(
        String bookingId,
        WorklistStatus status,
        long expectedVersion,
        String reason,
        String actorId,
        String actorRole
) {}
