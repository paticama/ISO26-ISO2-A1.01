package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.catalogue.GuidelineNotFoundException;
import com.sescam.radiodiagnostics.common.orders.FollowUpNotFoundException;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedFollowUpAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps UC-PAT-04 exceptions to explicit HTTP status codes and error codes. */
@RestControllerAdvice(assignableTypes = PatientFollowUpRestController.class)
public class PatientFollowUpExceptionHandler {

    @ExceptionHandler(UnauthorizedFollowUpAccessException.class)
    public ResponseEntity<FollowUpErrorResponse> handleForbidden(UnauthorizedFollowUpAccessException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new FollowUpErrorResponse("ACCESS_DENIED", ex.getMessage()));
    }

    @ExceptionHandler(FollowUpNotFoundException.class)
    public ResponseEntity<FollowUpErrorResponse> handleFollowUpNotFound(FollowUpNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new FollowUpErrorResponse("FOLLOW_UP_NOT_FOUND", ex.getMessage()));
    }

    @ExceptionHandler(GuidelineNotFoundException.class)
    public ResponseEntity<FollowUpErrorResponse> handleGuidelineNotFound(GuidelineNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new FollowUpErrorResponse("GUIDELINE_NOT_FOUND", ex.getMessage()));
    }

    public record FollowUpErrorResponse(String code, String message) {
    }
}
