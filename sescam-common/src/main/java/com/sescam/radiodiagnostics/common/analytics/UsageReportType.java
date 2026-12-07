package com.sescam.radiodiagnostics.common.analytics;

/** Usage reports a System Administrator can generate (UC-ADM-05 step 2). Proposal to ratify by the team. */
public enum UsageReportType {
    /** Audited actions, distinct active users, access denials and failed operations per group. */
    SYSTEM_ACTIVITY,
    /** Only refused accesses ({@code *_ACCESS_DENIED}) per group, to spot misconfigured roles. */
    ACCESS_DENIALS,
    /** Only failed operations ({@code *_FAILED}) per group, to spot unstable modules or integrations. */
    FAILED_OPERATIONS
}
