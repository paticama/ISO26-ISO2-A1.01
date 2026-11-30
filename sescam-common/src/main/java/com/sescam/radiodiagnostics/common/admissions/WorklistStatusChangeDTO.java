package com.sescam.radiodiagnostics.common.admissions;

import java.time.Instant;

/** Audit history entry for an operational worklist-status transition. */
public record WorklistStatusChangeDTO(
        WorklistStatus fromStatus,
        WorklistStatus toStatus,
        String actorId,
        String reason,
        Instant changedAt
) {}
