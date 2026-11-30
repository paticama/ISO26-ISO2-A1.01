package com.sescam.radiodiagnostics.server.diagnostics;

import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryException;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticRecordNotFoundException;
import com.sescam.radiodiagnostics.common.diagnostics.EhrUnavailableException;
import com.sescam.radiodiagnostics.common.diagnostics.ReportNotAvailableException;
import com.sescam.radiodiagnostics.common.diagnostics.UnauthorizedHistoryAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps UC-PAT-02 exceptions to explicit HTTP status codes and payloads. */
@RestControllerAdvice(assignableTypes = PatientHistoryRestController.class)
public class PatientHistoryExceptionHandler {

    @ExceptionHandler(UnauthorizedHistoryAccessException.class)
    public ResponseEntity<HistoryErrorResponse> handleForbidden(UnauthorizedHistoryAccessException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new HistoryErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    @ExceptionHandler(DiagnosticRecordNotFoundException.class)
    public ResponseEntity<HistoryErrorResponse> handleNotFound(DiagnosticRecordNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new HistoryErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    @ExceptionHandler(ReportNotAvailableException.class)
    public ResponseEntity<HistoryErrorResponse> handleConflict(ReportNotAvailableException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new HistoryErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    @ExceptionHandler(EhrUnavailableException.class)
    public ResponseEntity<HistoryErrorResponse> handleEhrUnavailable(DiagnosticHistoryException ex) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(new HistoryErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    public record HistoryErrorResponse(String code, String message) {
    }
}
