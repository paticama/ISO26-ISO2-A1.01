package com.sescam.radiodiagnostics.common.communication;

/** The actor may not use the patient incident area. HTTP 403, error {@code ACCESS_DENIED}. */
public class UnauthorizedIncidentAccessException extends RuntimeException {

    public UnauthorizedIncidentAccessException(String message) {
        super(message);
    }
}
