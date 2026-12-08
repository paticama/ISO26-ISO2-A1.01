package com.sescam.radiodiagnostics.client.orders;

/** Exception raised when patient follow-up or clinical guideline REST calls fail. */
public class PatientFollowUpClientException extends RuntimeException {

    private final String code;
    private final int status;

    public PatientFollowUpClientException(String code, int status, String message) {
        super(message);
        this.code = code;
        this.status = status;
    }

    public String getCode() {
        return code;
    }

    public int getStatus() {
        return status;
    }
}
