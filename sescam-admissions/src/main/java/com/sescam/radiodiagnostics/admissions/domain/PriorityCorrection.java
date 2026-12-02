package com.sescam.radiodiagnostics.admissions.domain;

import com.sescam.radiodiagnostics.common.admissions.PriorityCorrectionDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.Instant;
import java.util.Objects;

/**
 * One priority correction of a waitlist entry (UC-AAD-03 A3). It is immutable: once recorded, the original value,
 * the new value, the reason, the actor and the timestamp cannot change.
 */
public final class PriorityCorrection {

    /** Null when the entry had no priority (INCOMPLETE, A2). */
    private final PriorityLevel previousPriority;
    private final PriorityLevel newPriority;
    private final String reason;
    private final String correctedBy;
    private final Instant correctedAt;

    public PriorityCorrection(PriorityLevel previousPriority, PriorityLevel newPriority, String reason,
                              String correctedBy, Instant correctedAt) {
        this.previousPriority = previousPriority;
        this.newPriority = Objects.requireNonNull(newPriority);
        this.reason = Objects.requireNonNull(reason);
        this.correctedBy = Objects.requireNonNull(correctedBy);
        this.correctedAt = Objects.requireNonNull(correctedAt);
    }

    public PriorityCorrectionDTO toDTO() {
        return new PriorityCorrectionDTO(previousPriority, newPriority, reason, correctedBy, correctedAt);
    }
}
