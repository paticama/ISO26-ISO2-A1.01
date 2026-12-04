package com.sescam.radiodiagnostics.admissions.internal;

import com.sescam.radiodiagnostics.common.admissions.WaitlistPolicyGateway;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.util.List;

/**
 * Default waitlist priority policy until it is read from C2 (PolicyService), as DefaultBookingPolicyGateway does
 * for UC-AAD-05. Same priority order as BookingServiceImpl.listPendingRequests.
 */
public class DefaultWaitlistPolicyGateway implements WaitlistPolicyGateway {

    private static final int DEFAULT_LOOKAHEAD_DAYS = 14;

    @Override
    public List<PriorityLevel> priorityOrder() {
        return List.of(PriorityLevel.STAT_URGENT, PriorityLevel.PREFERENTIAL, PriorityLevel.ROUTINE);
    }

    @Override
    public int capacityLookaheadDays() {
        return DEFAULT_LOOKAHEAD_DAYS;
    }
}
