package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.InvalidIncidentDataException;
import com.sescam.radiodiagnostics.common.communication.LinkedItemNotOwnedException;
import com.sescam.radiodiagnostics.common.communication.UnauthorizedIncidentAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;
import java.util.Map;

/**
 * Maps the domain exceptions of UC-PAT-05 to HTTP status codes.
 */
@RestControllerAdvice(assignableTypes = PatientIncidentRestController.class)
public class PatientIncidentExceptionHandler {

    @ExceptionHandler(InvalidIncidentDataException.class)
    public ResponseEntity<Map<String, Object>> handleInvalid(InvalidIncidentDataException ex) {
        return body(HttpStatus.BAD_REQUEST, "INVALID_INCIDENT_DATA", ex.getMessage(), ex.getInvalidFields());
    }

    @ExceptionHandler(LinkedItemNotOwnedException.class)
    public ResponseEntity<Map<String, Object>> handleLinkedItem(LinkedItemNotOwnedException ex) {
        return body(HttpStatus.FORBIDDEN, "ACCESS_DENIED", ex.getMessage(), List.of("linkedItemId"));
    }

    @ExceptionHandler(UnauthorizedIncidentAccessException.class)
    public ResponseEntity<Map<String, Object>> handleUnauthorized(UnauthorizedIncidentAccessException ex) {
        return body(HttpStatus.FORBIDDEN, "ACCESS_DENIED", ex.getMessage(), List.of());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        return body(HttpStatus.BAD_REQUEST, "INVALID_INCIDENT_DATA",
                "The incident request could not be read.", List.of());
    }

    private static ResponseEntity<Map<String, Object>> body(HttpStatus status, String error, String message,
                                                            List<String> invalidFields) {
        return ResponseEntity.status(status)
                .body(Map.of("error", error, "message", message, "invalidFields", invalidFields));
    }
}
