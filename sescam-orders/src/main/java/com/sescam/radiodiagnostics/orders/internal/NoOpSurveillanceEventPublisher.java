package com.sescam.radiodiagnostics.orders.internal;

import com.sescam.radiodiagnostics.common.orders.FollowUpQueuedEvent;
import com.sescam.radiodiagnostics.common.orders.SurveillanceEventPublisher;

/**
 * TEMPORARY stand-in until the waitlist of C5 (UC-AAD-03) subscribes to the follow-ups of UC-PHY-02.
 */
public class NoOpSurveillanceEventPublisher implements SurveillanceEventPublisher {

    @Override
    public void publishFollowUpQueued(FollowUpQueuedEvent event) {
        // nobody listens yet
    }
}
