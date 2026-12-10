package com.sescam.radiodiagnostics.common.communication;

import java.util.List;

public class InvalidSurveyAnswersException extends RuntimeException {
    private final List<String> invalidFields;
    public InvalidSurveyAnswersException(String message, List<String> invalidFields) {
        super(message);
        this.invalidFields = invalidFields == null ? List.of() : List.copyOf(invalidFields);
    }
    public List<String> getInvalidFields() { return invalidFields; }
}
