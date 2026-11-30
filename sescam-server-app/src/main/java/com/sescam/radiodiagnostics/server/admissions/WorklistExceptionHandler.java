package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.WorklistException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Explicit HTTP mapping for UC-AAD-04 errors. */
@RestControllerAdvice(assignableTypes = WorklistRestController.class)
public class WorklistExceptionHandler {
    @ExceptionHandler(WorklistException.class)
    public ResponseEntity<WorklistErrorResponse> handle(WorklistException ex) {
        HttpStatus status = switch (ex.getCode()) {
            case "UNAUTHORIZED_SCOPE" -> HttpStatus.FORBIDDEN;
            case "APPOINTMENT_NOT_FOUND" -> HttpStatus.NOT_FOUND;
            case "STALE_WORKLIST_DATA", "INVALID_STATUS_TRANSITION" -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(new WorklistErrorResponse(ex.getCode(), ex.getMessage()));
    }
    public record WorklistErrorResponse(String code, String message) { }
}
