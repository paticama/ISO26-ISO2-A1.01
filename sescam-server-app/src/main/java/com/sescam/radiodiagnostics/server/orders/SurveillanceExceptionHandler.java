package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeNotFoundException;
import com.sescam.radiodiagnostics.common.orders.IneligibleSurveillanceExamException;
import com.sescam.radiodiagnostics.common.orders.InvalidOrderDataException;
import com.sescam.radiodiagnostics.common.orders.SafetyAlertException;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanNotFoundException;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedOrderAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * Maps the domain exceptions of UC-PHY-02 to HTTP status codes.
 */
@RestControllerAdvice(assignableTypes = SurveillanceRestController.class)
public class SurveillanceExceptionHandler {

    @ExceptionHandler(UnauthorizedOrderAccessException.class)
    public ResponseEntity<Map<String, Object>> handleUnauthorized(UnauthorizedOrderAccessException ex) {
        return body(HttpStatus.FORBIDDEN, Map.of("error", "FORBIDDEN", "message", ex.getMessage()));
    }

    @ExceptionHandler(InvalidOrderDataException.class)
    public ResponseEntity<Map<String, Object>> handleInvalid(InvalidOrderDataException ex) {
        return body(HttpStatus.BAD_REQUEST, Map.of("error", "INVALID_DATA", "message", ex.getMessage(),
                "invalidFields", ex.getInvalidFields()));
    }

    /** An unknown recurrence interval or priority in the JSON body. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleUnreadable(HttpMessageNotReadableException ex) {
        return body(HttpStatus.BAD_REQUEST, Map.of("error", "INVALID_DATA",
                "message", "The request body is not a valid surveillance plan."));
    }

    @ExceptionHandler(ExamTypeNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleExamNotFound(ExamTypeNotFoundException ex) {
        return body(HttpStatus.NOT_FOUND, Map.of("error", "EXAM_TYPE_NOT_FOUND", "message", ex.getMessage()));
    }

    @ExceptionHandler(SurveillancePlanNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handlePlanNotFound(SurveillancePlanNotFoundException ex) {
        return body(HttpStatus.NOT_FOUND, Map.of("error", "PLAN_NOT_FOUND", "message", ex.getMessage()));
    }

    /** 3a: the client redirects to a single order (UC-PHY-01). */
    @ExceptionHandler(IneligibleSurveillanceExamException.class)
    public ResponseEntity<Map<String, Object>> handleIneligible(IneligibleSurveillanceExamException ex) {
        return body(HttpStatus.UNPROCESSABLE_ENTITY, Map.of("error", "INELIGIBLE_EXAM_TYPE",
                "message", ex.getMessage(), "examTypeCode", ex.getExamTypeCode()));
    }

    @ExceptionHandler(SafetyAlertException.class)
    public ResponseEntity<Map<String, Object>> handleSafetyAlert(SafetyAlertException ex) {
        return body(HttpStatus.UNPROCESSABLE_ENTITY, Map.of("error", "SAFETY_ALERT", "message", ex.getMessage(),
                "constraints", ex.getConstraints()));
    }

    private static ResponseEntity<Map<String, Object>> body(HttpStatus status, Map<String, Object> body) {
        return ResponseEntity.status(status).body(body);
    }
}
