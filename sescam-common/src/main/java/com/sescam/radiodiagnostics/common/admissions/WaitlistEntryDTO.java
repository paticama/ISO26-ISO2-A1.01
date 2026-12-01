package com.sescam.radiodiagnostics.common.admissions;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.Instant;
import java.util.List;

/**
 * A pending examination request in the waitlist (UC-AAD-03).
 *
 * @param priority         current (effective) priority; null when the entry is INCOMPLETE (A2)
 * @param originalPriority priority given by the physician in the order, kept for traceability (A3)
 * @param requestedAt      when the order was made; the waiting time counts from here
 * @param queuePosition    1..n for WAITING and CONFIRMED entries, null otherwise
 * @param version          optimistic-locking version; every change adds one
 * @param corrections      history of priority corrections, oldest first (A3)
 */
public record WaitlistEntryDTO(
        String entryId,
        String orderId,
        String patientId,
        String examTypeCode,
        String examTypeName,
        String modality,
        PriorityLevel priority,
        PriorityLevel originalPriority,
        Instant requestedAt,
        WaitlistStatus status,
        Integer queuePosition,
        long version,
        List<PriorityCorrectionDTO> corrections
) {
    public WaitlistEntryDTO {
        corrections = corrections == null ? List.of() : List.copyOf(corrections);
    }
}
