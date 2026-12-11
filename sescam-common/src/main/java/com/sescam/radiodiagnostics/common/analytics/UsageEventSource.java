package com.sescam.radiodiagnostics.common.analytics;

import java.time.LocalDate;

/**
 * Read-only outbound port of C10 to the audit trail of C1 (UC-ADM-05, ADR-014). The server wires an adapter over
 * {@code AuditQueryService}; the requester's identity is passed through, so C1 applies and audits its own access rules.
 *
 * <p>Implementations read day by day when needed and never fail the whole report for a day that cannot be read
 * completely: that day goes into {@link UsageEventBatchDTO#unreadDays()}. If the audit store cannot be queried at
 * all they throw {@link ReportingSourceUnavailableException} (A4).</p>
 */
public interface UsageEventSource {

    /** Audited events from {@code fromDate} to {@code toDate}, both inclusive (Europe/Madrid days). */
    UsageEventBatchDTO readEvents(LocalDate fromDate, LocalDate toDate, String requesterId, String requesterRole);
}
