package com.sescam.radiodiagnostics.common.analytics;

/** Explicit data-quality state reported alongside every operational report (UC-AAD-06). */
public enum ReportDataQualityStatus {
    COMPLETE,
    EMPTY,
    RESTRICTED,
    INCOMPLETE
}
