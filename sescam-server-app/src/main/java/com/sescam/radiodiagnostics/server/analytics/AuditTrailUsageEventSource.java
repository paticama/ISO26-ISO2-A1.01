package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import com.sescam.radiodiagnostics.common.analytics.UsageEventBatchDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageEventDTO;
import com.sescam.radiodiagnostics.common.analytics.UsageEventSource;
import com.sescam.radiodiagnostics.common.security.AuditQueryFailedException;
import com.sescam.radiodiagnostics.common.security.AuditQueryService;
import com.sescam.radiodiagnostics.common.security.AuditQueryTooBroadException;
import com.sescam.radiodiagnostics.common.security.AuditRecordDTO;
import com.sescam.radiodiagnostics.common.security.AuditSearchCriteriaDTO;
import com.sescam.radiodiagnostics.common.security.AuditSearchResultDTO;
import com.sescam.radiodiagnostics.common.security.InvalidAuditQueryException;
import com.sescam.radiodiagnostics.common.security.UnauthorizedAuditAccessException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Adapter of the C10 {@link UsageEventSource} port over the audit search of C1 (UC-ADM-05). The requester's identity is
 * passed through, so C1 applies and audits its own access rules. The whole period is read first; if C1 considers it
 * too broad the adapter reads day by day, and a day that is still too broad is reported as unread instead of being
 * silently truncated.
 */
public class AuditTrailUsageEventSource implements UsageEventSource {

    private final AuditQueryService auditQueryService;
    private final ZoneId zone;

    public AuditTrailUsageEventSource(AuditQueryService auditQueryService, ZoneId zone) {
        this.auditQueryService = Objects.requireNonNull(auditQueryService, "auditQueryService must not be null");
        this.zone = Objects.requireNonNull(zone, "zone must not be null");
    }

    @Override
    public UsageEventBatchDTO readEvents(LocalDate fromDate, LocalDate toDate, String requesterId,
                                         String requesterRole) {
        try {
            AuditSearchResultDTO all = search(fromDate, toDate, requesterId, requesterRole);
            return new UsageEventBatchDTO(map(all.events()), List.of());
        } catch (AuditQueryTooBroadException tooBroad) {
            return readDayByDay(fromDate, toDate, requesterId, requesterRole);
        } catch (RuntimeException ex) {
            throw translate(ex);
        }
    }

    private UsageEventBatchDTO readDayByDay(LocalDate fromDate, LocalDate toDate, String requesterId,
                                            String requesterRole) {
        List<UsageEventDTO> events = new ArrayList<>();
        List<LocalDate> unread = new ArrayList<>();
        for (LocalDate day = fromDate; !day.isAfter(toDate); day = day.plusDays(1)) {
            try {
                events.addAll(map(search(day, day, requesterId, requesterRole).events()));
            } catch (AuditQueryTooBroadException tooBroad) {
                unread.add(day);
            } catch (RuntimeException ex) {
                throw translate(ex);
            }
        }
        return new UsageEventBatchDTO(events, unread);
    }

    /** The audit search includes both ends, so the end is the last nanosecond of the last day. */
    private AuditSearchResultDTO search(LocalDate from, LocalDate to, String requesterId, String requesterRole) {
        Instant start = from.atStartOfDay(zone).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(zone).toInstant().minusNanos(1);
        return auditQueryService.searchEvents(
                new AuditSearchCriteriaDTO(start, end, null, null, null), requesterId, requesterRole);
    }

    private static List<UsageEventDTO> map(List<AuditRecordDTO> records) {
        return records.stream()
                .map(r -> new UsageEventDTO(r.timestamp(), r.actorId(), r.action()))
                .toList();
    }

    private static RuntimeException translate(RuntimeException ex) {
        if (ex instanceof UnauthorizedAuditAccessException) {
            return new UnauthorizedReportAccessException(ex.getMessage());
        }
        if (ex instanceof AuditQueryFailedException || ex instanceof InvalidAuditQueryException) {
            return new ReportingSourceUnavailableException(
                    "The audit trail could not be read. Incomplete statistics are not returned.", ex);
        }
        return ex;
    }
}
