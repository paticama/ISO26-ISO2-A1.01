package com.sescam.radiodiagnostics.common.admissions;

/** Explicit UC-AAD-04 domain error with a stable API code. */
public class WorklistException extends RuntimeException {
    private final String code;

    public WorklistException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() { return code; }
}
