package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.*;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.List;
import java.util.Map;

@RestControllerAdvice(assignableTypes = PatientSurveyRestController.class)
public class PatientSurveyExceptionHandler {
    @ExceptionHandler(InvalidSurveyAnswersException.class)
    ResponseEntity<Map<String, Object>> invalid(InvalidSurveyAnswersException ex) {
        return body(HttpStatus.BAD_REQUEST, "INVALID_SURVEY_ANSWERS", ex.getMessage(), ex.getInvalidFields());
    }
    @ExceptionHandler(SurveyAlreadySubmittedException.class)
    ResponseEntity<Map<String, Object>> duplicate(SurveyAlreadySubmittedException ex) {
        return body(HttpStatus.CONFLICT, "SURVEY_ALREADY_SUBMITTED", ex.getMessage(), List.of());
    }
    @ExceptionHandler(SurveyNotAvailableException.class)
    ResponseEntity<Map<String, Object>> unavailable(SurveyNotAvailableException ex) {
        return body(HttpStatus.NOT_FOUND, "SURVEY_NOT_AVAILABLE", ex.getMessage(), List.of());
    }
    @ExceptionHandler(SurveyAccessDeniedException.class)
    ResponseEntity<Map<String, Object>> denied(SurveyAccessDeniedException ex) {
        return body(HttpStatus.FORBIDDEN, "ACCESS_DENIED", ex.getMessage(), List.of());
    }
    private static ResponseEntity<Map<String, Object>> body(HttpStatus status, String error, String message, List<String> fields) {
        return ResponseEntity.status(status).body(Map.of("error", error, "message", message, "invalidFields", fields));
    }
}
