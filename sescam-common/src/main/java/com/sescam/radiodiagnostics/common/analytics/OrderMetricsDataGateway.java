package com.sescam.radiodiagnostics.common.analytics;

import java.util.List;

/**
 * Read-only outbound port of C10 to C4 (orders, surveillance plans) and C5 (bookings) for UC-PHY-06. Implemented in
 * the server app; it never changes any order, plan or booking. Room capacity comes from C3 through
 * {@link OperationalDataGateway#readScheduleCapacity}.
 */
public interface OrderMetricsDataGateway {

    /** All orders prescribed by the physician, in no particular order. */
    List<OrderMetricsSnapshotDTO> readOrdersOf(String physicianId);

    /** All follow-ups of the surveillance plans prescribed by the physician, in no particular order. */
    List<FollowUpSnapshotDTO> readFollowUpsOf(String physicianId);

    /**
     * Whether admissions bookings can be linked to the follow-ups they fulfil. While it is {@code false}, follow-up
     * adherence is reported as not available instead of 0% (no misleading results).
     */
    boolean followUpBookingsTracked();
}
