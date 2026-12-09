package com.sescam.radiodiagnostics.common.analytics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.Instant;
import java.time.LocalDateTime;

/**
 * Read-only snapshot of one order of C4 for UC-PHY-06, joined with its appointment in C5. The milestones come from
 * the order tracking history (UC-PHY-03); a milestone not reached yet is {@code null}.
 *
 * @param executedAt     first EXECUTED event of the order
 * @param reportedAt     first REPORTED event of the order
 * @param scheduledStart start of the active appointment; {@code null} when the order has none
 * @param resourceId     room/equipment of the active appointment (C3 resource); {@code null} when none
 */
public record OrderMetricsSnapshotDTO(
        String orderId,
        String examTypeCode,
        ModalityType modality,
        PriorityLevel priority,
        OrderStatus status,
        Instant orderedAt,
        Instant executedAt,
        Instant reportedAt,
        LocalDateTime scheduledStart,
        String resourceId,
        String locationId
) {
}
