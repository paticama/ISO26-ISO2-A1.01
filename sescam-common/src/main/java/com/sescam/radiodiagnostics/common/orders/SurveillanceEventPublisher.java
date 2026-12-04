package com.sescam.radiodiagnostics.common.orders;

/**
 * Outbound port of C4 for the hand-off surveillance plan -> admissions waitlist (ADR-014).
 *
 * <p>C5 (UC-AAD-03, waitlist) subscribes to it; until it does, the server wires a no-op implementation.
 */
public interface SurveillanceEventPublisher {

    /** Announces one future scheduling requirement of a surveillance plan. */
    void publishFollowUpQueued(FollowUpQueuedEvent event);
}
