package com.sescam.radiodiagnostics.common.analytics;

/**
 * System module an audited action belongs to (UC-ADM-05 grouping and filter). The module is derived from the action
 * name; actions that match no module are counted as {@link #OTHER}, never dropped.
 */
public enum UsageModule {
    SECURITY,
    CATALOGUE,
    SCHEDULES,
    ORDERS,
    ADMISSIONS,
    PATIENTS,
    DIAGNOSTICS,
    COMMUNICATION,
    INTEGRATION,
    ANALYTICS,
    OTHER
}
