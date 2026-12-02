package com.sescam.radiodiagnostics.common.admissions;

import java.util.Objects;

/** Domain error of UC-AAD-03 with a stable code that the REST layer maps to an HTTP status. */
public class WaitlistException extends RuntimeException {

    private final WaitlistErrorCode code;

    public WaitlistException(WaitlistErrorCode code, String message) {
        super(message);
        this.code = Objects.requireNonNull(code);
    }

    public WaitlistErrorCode getCode() {
        return code;
    }
}
