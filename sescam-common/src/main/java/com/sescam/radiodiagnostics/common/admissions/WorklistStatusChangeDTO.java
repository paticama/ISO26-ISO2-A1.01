package com.sescam.radiodiagnostics.common.admissions;

import java.time.Instant;

/** An auditable operational-status transition on a worklist appointment. */
public record WorklistStatusChangeDTO(
        WorklistStatus fromStatus,
        WorklistStatus toStatus,
        String actorId,
        String reason,
        Instant changedAt
) {
}
