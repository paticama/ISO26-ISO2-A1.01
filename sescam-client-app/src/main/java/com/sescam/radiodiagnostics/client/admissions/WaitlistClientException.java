package com.sescam.radiodiagnostics.client.admissions;

/** Client-side error of UC-AAD-03 carrying the server error code (for example CAPACITY_UNAVAILABLE) and HTTP status. */
public class WaitlistClientException extends RuntimeException {

    private final String code;
    private final int statusCode;

    public WaitlistClientException(String code, int statusCode, String message) {
        super(message);
        this.code = code;
        this.statusCode = statusCode;
    }

    public String getCode() {
        return code;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
