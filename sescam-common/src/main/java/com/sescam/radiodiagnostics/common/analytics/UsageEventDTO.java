package com.sescam.radiodiagnostics.common.analytics;

import java.time.Instant;

/**
 * Minimal view of one audited event for usage statistics (UC-ADM-05): when, who and what. Resource keys, values and
 * details of the audit record are deliberately left out.
 */
public record UsageEventDTO(
        Instant timestamp,
        String actorId,
        String action
) {
}
