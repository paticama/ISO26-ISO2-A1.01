package com.sescam.radiodiagnostics.common.analytics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.LocalDate;

/**
 * Step 2 of UC-PHY-06: filters of the physician's operational metrics. The date range is mandatory and inclusive
 * (at most {@link #MAX_RANGE_DAYS} days); the other filters are optional and {@code null} means "any".
 *
 * <p>The range selects the orders prescribed in it (waiting times, volumes, backlog), the appointments scheduled in
 * it (resource utilization) and the follow-ups due in it (surveillance adherence).
 *
 * @param examTypeCode procedure type of the catalogue (C2), e.g. {@code CT-HEAD}
 * @param actorId      physician consulting the metrics; only their own orders and plans are counted
 */
public record MetricsFilterDTO(
        LocalDate fromDate,
        LocalDate toDate,
        ModalityType modality,
        String examTypeCode,
        PriorityLevel priority,
        String actorId,
        String actorRole
) {
    public static final long MAX_RANGE_DAYS = 366;
}
