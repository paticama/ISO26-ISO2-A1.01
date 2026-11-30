package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.DailyWorklistException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Explicit API error mapping for UC-AAD-04. */
@RestControllerAdvice(assignableTypes = DailyWorklistRestController.class)
public class DailyWorklistExceptionHandler {
    @ExceptionHandler(DailyWorklistException.class)
    public ResponseEntity<WorklistErrorResponse> handle(DailyWorklistException exception) {
        HttpStatus status = switch (exception.getCode()) {
            case "UNAUTHORIZED_SCOPE" -> HttpStatus.FORBIDDEN;
            case "APPOINTMENT_NOT_FOUND" -> HttpStatus.NOT_FOUND;
            case "STALE_WORKLIST_DATA", "INVALID_STATUS_TRANSITION" -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(new WorklistErrorResponse(exception.getCode(), exception.getMessage()));
    }

    public record WorklistErrorResponse(String code, String message) { }
}
