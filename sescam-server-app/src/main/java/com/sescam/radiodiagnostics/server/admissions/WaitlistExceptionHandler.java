package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.WaitlistErrorCode;
import com.sescam.radiodiagnostics.common.admissions.WaitlistException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Explicit HTTP mapping of the UC-AAD-03 error codes; the body always carries {code, message}. */
@RestControllerAdvice(assignableTypes = WaitlistRestController.class)
public class WaitlistExceptionHandler {

    @ExceptionHandler(WaitlistException.class)
    public ResponseEntity<WaitlistErrorResponse> handle(WaitlistException ex) {
        return ResponseEntity.status(statusFor(ex.getCode()))
                .body(new WaitlistErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    static HttpStatus statusFor(WaitlistErrorCode code) {
        return switch (code) {
            case UNAUTHORIZED_OPERATION -> HttpStatus.FORBIDDEN;
            case WAITLIST_ENTRY_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_WAITLIST_DATA -> HttpStatus.BAD_REQUEST;
            case DUPLICATE_WAITLIST_ENTRY, MISSING_PRIORITY, INVALID_REQUEST_STATE, CAPACITY_UNAVAILABLE ->
                    HttpStatus.CONFLICT;
        };
    }

    public record WaitlistErrorResponse(String code, String message) { }
}
