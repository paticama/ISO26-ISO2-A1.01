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

/** Translates C10 operational-reporting exceptions into explicit REST error payloads (UC-AAD-06). */
@RestControllerAdvice(assignableTypes = OperationalReportRestController.class)
public class OperationalReportExceptionHandler {

    @ExceptionHandler(UnauthorizedReportAccessException.class)
    public ResponseEntity<Map<String, Object>> handleUnauthorized(UnauthorizedReportAccessException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "code", ex.getCode().name(),
                "message", ex.getMessage()
        ));
    }

    @ExceptionHandler(InvalidReportFilterException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidFilter(InvalidReportFilterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "code", ex.getCode().name(),
                "message", ex.getMessage(),
                "invalidFields", ex.getInvalidFields()
        ));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String field = ex.getName() != null ? ex.getName() : "filter";
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "code", "INVALID_REPORT_FILTER",
                "message", "Invalid value for parameter '" + field + "'.",
                "invalidFields", List.of(field)
        ));
    }

    @ExceptionHandler(ReportExportException.class)
    public ResponseEntity<Map<String, Object>> handleExportFailure(ReportExportException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(Map.of(
                "code", ex.getCode().name(),
                "message", ex.getMessage()
        ));
    }

    @ExceptionHandler(ReportingSourceUnavailableException.class)
    public ResponseEntity<Map<String, Object>> handleSourceUnavailable(ReportingSourceUnavailableException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                "code", ex.getCode().name(),
                "message", ex.getMessage()
        ));
    }
}
