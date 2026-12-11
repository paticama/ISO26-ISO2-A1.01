package com.sescam.radiodiagnostics.common.analytics;

import java.time.LocalDate;
import java.util.List;

/**
 * Events read from the audit trail for a usage report (UC-ADM-05).
 *
 * @param events     the events that could be read
 * @param unreadDays days whose events could not be read completely (e.g. more than the audit search allows); the
 *                   report is then {@code INCOMPLETE}, never presented as complete
 */
public record UsageEventBatchDTO(
        List<UsageEventDTO> events,
        List<LocalDate> unreadDays
) {
    public UsageEventBatchDTO {
        events = events == null ? List.of() : List.copyOf(events);
        unreadDays = unreadDays == null ? List.of() : List.copyOf(unreadDays);
    }
}
