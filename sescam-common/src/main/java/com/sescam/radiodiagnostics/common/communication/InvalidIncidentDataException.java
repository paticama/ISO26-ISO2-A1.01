package com.sescam.radiodiagnostics.common.communication;

import java.util.List;

/** Incident data missing or invalid. HTTP 400, error {@code INVALID_INCIDENT_DATA}. */
public class InvalidIncidentDataException extends RuntimeException {

    private final List<String> invalidFields;

    public InvalidIncidentDataException(String message, List<String> invalidFields) {
        super(message);
        this.invalidFields = List.copyOf(invalidFields);
    }

    /** Names of the {@link SubmitIncidentDTO} components that failed, e.g. {@code description}. */
    public List<String> getInvalidFields() {
        return invalidFields;
    }
}
