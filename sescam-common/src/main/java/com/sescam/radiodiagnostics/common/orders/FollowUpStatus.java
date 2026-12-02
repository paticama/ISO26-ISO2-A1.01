package com.sescam.radiodiagnostics.common.orders;

/**
 * State of one follow-up of a surveillance plan. UC-PHY-02 only creates {@link #QUEUED} follow-ups; admissions (C5)
 * books them and later use cases may cancel them.
 */
public enum FollowUpStatus {
    QUEUED,
    SCHEDULED,
    CANCELLED
}
