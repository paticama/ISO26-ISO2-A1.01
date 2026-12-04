package com.sescam.radiodiagnostics.client.communication;

import java.util.List;

/** Client-side exception wrapping the failures of the UC-PAT-05 incident endpoints. */
public class IncidentClientException extends RuntimeException {

    /** Kind of failure, used by the view to choose the message. */
    public enum Kind { FORBIDDEN, LINK_NOT_OWNED, INVALID_DATA, SERVER_UNREACHABLE, FAILED }

    private final Kind kind;
    private final List<String> invalidFields;

    public IncidentClientException(Kind kind, String message, List<String> invalidFields) {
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

    /** True when the patient may try again (the server could not be reached or failed unexpectedly). */
    public boolean canRetry() {
        return kind == Kind.SERVER_UNREACHABLE || kind == Kind.FAILED;
    }
}
