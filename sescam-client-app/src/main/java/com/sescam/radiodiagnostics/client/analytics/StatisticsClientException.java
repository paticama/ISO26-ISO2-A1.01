package com.sescam.radiodiagnostics.client.analytics;

import java.util.List;

/** Client-side exception wrapping the failures of the UC-ADM-05 usage statistics endpoints. */
public class StatisticsClientException extends RuntimeException {

    /** Kind of failure, used by the view to choose the message. */
    public enum Kind { FORBIDDEN, INVALID_REQUEST, SOURCE_UNAVAILABLE, EXPORT_FAILED, SERVER_UNREACHABLE, FAILED }

    private final Kind kind;
    private final List<String> invalidFields;

    public StatisticsClientException(Kind kind, String message, List<String> invalidFields) {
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
