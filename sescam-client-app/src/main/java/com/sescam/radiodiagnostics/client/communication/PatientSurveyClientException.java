package com.sescam.radiodiagnostics.client.communication;

import java.util.List;

/** Client-side exception wrapping failures from the UC-PAT-06 survey endpoints. */
public class PatientSurveyClientException extends RuntimeException {

    public enum Kind { FORBIDDEN, INVALID_ANSWERS, NOT_AVAILABLE, ALREADY_SUBMITTED, SERVER_UNREACHABLE, FAILED }

    private final Kind kind;
    private final List<String> invalidFields;

    public PatientSurveyClientException(Kind kind, String message, List<String> invalidFields) {
        super(message);
        this.kind = kind;
        this.invalidFields = invalidFields == null ? List.of() : List.copyOf(invalidFields);
    }

    public Kind getKind() {
        return kind;
    }

    public List<String> getInvalidFields() {
        return invalidFields;
    }
}
