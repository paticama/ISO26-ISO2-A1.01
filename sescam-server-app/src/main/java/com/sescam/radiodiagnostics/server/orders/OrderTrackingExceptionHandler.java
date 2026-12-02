package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.orders.AppointmentReleaseException;
import com.sescam.radiodiagnostics.common.orders.ConcurrentOrderChangeException;
import com.sescam.radiodiagnostics.common.orders.InvalidOrderDataException;
import com.sescam.radiodiagnostics.common.orders.OrderNotFoundException;
import com.sescam.radiodiagnostics.common.orders.OrderNotModifiableException;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedOrderAccessException;
import com.sescam.radiodiagnostics.common.schedules.ScheduleException;
import com.sescam.radiodiagnostics.common.schedules.UnauthorizedScheduleOperationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.Map;

/**
 * Maps the domain exceptions of UC-PHY-03 to HTTP status codes.
 */
@RestControllerAdvice(assignableTypes = OrderTrackingRestController.class)
public class OrderTrackingExceptionHandler {

    @ExceptionHandler(UnauthorizedOrderAccessException.class)
    public ResponseEntity<Map<String, Object>> handleUnauthorized(UnauthorizedOrderAccessException ex) {
        return body(HttpStatus.FORBIDDEN, Map.of("error", "FORBIDDEN", "message", ex.getMessage()));
    }

    @ExceptionHandler(InvalidOrderDataException.class)
    public ResponseEntity<Map<String, Object>> handleInvalid(InvalidOrderDataException ex) {
        return body(HttpStatus.BAD_REQUEST, Map.of("error", "INVALID_DATA", "message", ex.getMessage(),
                "invalidFields", ex.getInvalidFields()));
    }

    /** Unknown status, modality, priority or date in the query, or an unreadable body. */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, Object>> handleUnreadable(Exception ex) {
        return body(HttpStatus.BAD_REQUEST, Map.of("error", "INVALID_DATA", "message", "The request is not valid."));
    }

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(OrderNotFoundException ex) {
        return body(HttpStatus.NOT_FOUND, Map.of("error", "ORDER_NOT_FOUND", "message", ex.getMessage()));
    }

    @ExceptionHandler(OrderNotModifiableException.class)
    public ResponseEntity<Map<String, Object>> handleNotModifiable(OrderNotModifiableException ex) {
        return body(HttpStatus.CONFLICT, Map.of("error", "ORDER_NOT_MODIFIABLE", "message", ex.getMessage(),
                "status", ex.getStatus().name()));
    }

    @ExceptionHandler(ConcurrentOrderChangeException.class)
    public ResponseEntity<Map<String, Object>> handleConcurrent(ConcurrentOrderChangeException ex) {
        return body(HttpStatus.CONFLICT, Map.of("error", "CONCURRENT_MODIFICATION", "message", ex.getMessage()));
    }

    @ExceptionHandler(AppointmentReleaseException.class)
    public ResponseEntity<Map<String, Object>> handleRelease(AppointmentReleaseException ex) {
        return body(HttpStatus.CONFLICT, Map.of("error", "APPOINTMENT_NOT_RELEASED", "message", ex.getMessage()));
    }

    /** C3 refused the schedule query: 403 for its role check, 409 for anything else. */
    @ExceptionHandler(ScheduleException.class)
    public ResponseEntity<Map<String, Object>> handleSchedule(ScheduleException ex) {
        HttpStatus status = ex instanceof UnauthorizedScheduleOperationException ? HttpStatus.FORBIDDEN : HttpStatus.CONFLICT;
        return body(status, Map.of("error", "SCHEDULES_UNAVAILABLE", "message", ex.getMessage()));
    }

    private static ResponseEntity<Map<String, Object>> body(HttpStatus status, Map<String, Object> body) {
        return ResponseEntity.status(status).body(body);
    }
}
