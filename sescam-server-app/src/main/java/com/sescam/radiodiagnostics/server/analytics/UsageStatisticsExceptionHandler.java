package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.InvalidReportFilterException;
import com.sescam.radiodiagnostics.common.analytics.ReportExportException;
import com.sescam.radiodiagnostics.common.analytics.ReportingSourceUnavailableException;
import com.sescam.radiodiagnostics.common.analytics.UnauthorizedReportAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;
import java.util.Map;

/** Translates the C10 usage-statistics exceptions into explicit REST error payloads (UC-ADM-05). */
@RestControllerAdvice(assignableTypes = UsageStatisticsRestController.class)
public class UsageStatisticsExceptionHandler {

    @ExceptionHandler(UnauthorizedReportAccessException.class)
    public ResponseEntity<Map<String, Object>> handleUnauthorized(UnauthorizedReportAccessException ex) {
        return body(HttpStatus.FORBIDDEN, "ACCESS_DENIED", ex.getMessage(), List.of());
    }

    @ExceptionHandler(InvalidReportFilterException.class)
    public ResponseEntity<Map<String, Object>> handleInvalid(InvalidReportFilterException ex) {
        return body(HttpStatus.BAD_REQUEST, "INVALID_STATISTICS_REQUEST", ex.getMessage(), ex.getInvalidFields());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String field = ex.getName() != null ? ex.getName() : "filter";
        return body(HttpStatus.BAD_REQUEST, "INVALID_STATISTICS_REQUEST",
                "Invalid value for parameter '" + field + "'.", List.of(field));
    }

    @ExceptionHandler(ReportingSourceUnavailableException.class)
    public ResponseEntity<Map<String, Object>> handleSourceUnavailable(ReportingSourceUnavailableException ex) {
        return body(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", ex.getMessage(), List.of());
    }

    @ExceptionHandler(ReportExportException.class)
    public ResponseEntity<Map<String, Object>> handleExportFailure(ReportExportException ex) {
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "REPORT_EXPORT_FAILED", ex.getMessage(), List.of());
    }

    private static ResponseEntity<Map<String, Object>> body(HttpStatus status, String error, String message,
                                                            List<String> invalidFields) {
        return ResponseEntity.status(status).body(Map.of(
                "error", error,
                "message", message == null ? "" : message,
                "invalidFields", invalidFields));
    }
}
