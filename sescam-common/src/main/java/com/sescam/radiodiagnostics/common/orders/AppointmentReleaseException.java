package com.sescam.radiodiagnostics.common.orders;

/**
 * Admissions (C5) refused to release the appointment of an order being cancelled, e.g. inside the cancellation
 * window of the booking policy. The order is not cancelled. HTTP 409.
 */
public class AppointmentReleaseException extends RuntimeException {
    public AppointmentReleaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
