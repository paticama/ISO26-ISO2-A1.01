package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.DuplicateNotificationEventException;
import com.sescam.radiodiagnostics.common.communication.InvalidNotificationDataException;
import com.sescam.radiodiagnostics.common.communication.NoContactChannelException;
import com.sescam.radiodiagnostics.common.communication.NotificationFailedException;
import com.sescam.radiodiagnostics.common.communication.NotificationNotFoundException;
import com.sescam.radiodiagnostics.common.communication.TemplateNotFoundException;
import com.sescam.radiodiagnostics.common.communication.UnauthorizedNotificationAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps UC-PAT-03 exceptions to HTTP status codes and structured payloads. */
@RestControllerAdvice(assignableTypes = NotificationRestController.class)
public class NotificationExceptionHandler {

    @ExceptionHandler(UnauthorizedNotificationAccessException.class)
    public ResponseEntity<NotificationErrorResponse> handleForbidden(UnauthorizedNotificationAccessException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(new NotificationErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    @ExceptionHandler({NotificationNotFoundException.class, TemplateNotFoundException.class})
    public ResponseEntity<NotificationErrorResponse> handleNotFound(
            com.sescam.radiodiagnostics.common.communication.NotificationException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new NotificationErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    @ExceptionHandler(DuplicateNotificationEventException.class)
    public ResponseEntity<NotificationErrorResponse> handleDuplicate(DuplicateNotificationEventException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new NotificationErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    @ExceptionHandler({InvalidNotificationDataException.class, NoContactChannelException.class})
    public ResponseEntity<NotificationErrorResponse> handleBadRequest(
            com.sescam.radiodiagnostics.common.communication.NotificationException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new NotificationErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    @ExceptionHandler(NotificationFailedException.class)
    public ResponseEntity<NotificationErrorResponse> handleFailed(NotificationFailedException ex) {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(new NotificationErrorResponse(ex.getCode().name(), ex.getMessage()));
    }

    public record NotificationErrorResponse(String code, String message) {
    }
}
