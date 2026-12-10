package com.sescam.radiodiagnostics.common.analytics;

import java.time.LocalDate;

/**
 * Request of a usage report (UC-ADM-05 step 2).
 *
 * @param reportType mandatory
 * @param fromDate   first day, inclusive (Europe/Madrid); mandatory
 * @param toDate     last day, inclusive; mandatory, not in the future, at most {@link #MAX_PERIOD_DAYS} days after
 *                   {@code fromDate} (A3)
 * @param grouping   breakdown; null means {@link UsageGrouping#DAY}
 * @param module     optional filter: only actions of this module
 * @param actorId    authenticated requester
 * @param actorRole  role of the requester; must be a System Administrator (A1)
 */
public record UsageReportRequestDTO(
        UsageReportType reportType,
        LocalDate fromDate,
        LocalDate toDate,
        UsageGrouping grouping,
        UsageModule module,
        String actorId,
        String actorRole
) {
    /** Longest period of one report, the same limit as the audit search of UC-ADM-03. */
    public static final int MAX_PERIOD_DAYS = 31;
}
