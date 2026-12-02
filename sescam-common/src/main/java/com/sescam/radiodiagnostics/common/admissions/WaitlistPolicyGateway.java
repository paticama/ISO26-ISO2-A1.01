package com.sescam.radiodiagnostics.common.admissions;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.util.List;

/**
 * Outbound port to the priority policy configured by the System Administrator (C2 policies).
 * Admissions Staff only read it, so policy configuration stays separate from queue operations (UC-AAD-03).
 */
public interface WaitlistPolicyGateway {

    /** Priorities from most to least urgent; the queue is ordered by the index in this list. */
    List<PriorityLevel> priorityOrder();

    /** How many days ahead UC-AAD-03 looks for a compatible slot before transferring a request (A4). */
    int capacityLookaheadDays();
}
