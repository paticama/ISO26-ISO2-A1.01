package com.sescam.radiodiagnostics.common.analytics;

/** How a usage report is broken down (UC-ADM-05 step 2). */
public enum UsageGrouping {
    /** One row per calendar day (Europe/Madrid) of the period, days without activity included. */
    DAY,
    /** One row per system module (C1-C10), derived from the audited action. */
    MODULE,
    /** One row per audited action name, e.g. {@code ORDER_CREATED}. */
    ACTION
}
