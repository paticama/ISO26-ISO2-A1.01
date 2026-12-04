package com.sescam.radiodiagnostics.client.communication;

/** Exception thrown when notification REST calls fail or return an error payload. */
public class NotificationClientException extends RuntimeException {

    private final String code;
    private final int status;

    public NotificationClientException(String code, int status, String message) {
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
