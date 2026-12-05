package com.sescam.radiodiagnostics.common.analytics;

/** Explicit error codes for operational reporting (UC-AAD-06). */
public enum OperationalReportErrorCode {
    UNAUTHORIZED_REPORT_ACCESS,
    INVALID_REPORT_FILTER,
    NO_DATA,
    RESTRICTED_SCOPE,
    SOURCE_DATA_INCOMPLETE,
    REPORT_EXPORT_FAILED,
    SERVICE_UNAVAILABLE
}
