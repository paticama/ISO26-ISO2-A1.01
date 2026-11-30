package com.sescam.radiodiagnostics.common.admissions;

/** Explicit worklist contract error. */
public class DailyWorklistException extends RuntimeException {
    private final String code;

    public DailyWorklistException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
