package com.sescam.radiodiagnostics.common.orders;

/**
 * The surveillance plan does not exist or was not prescribed by the requesting physician. HTTP 404.
 */
public class SurveillancePlanNotFoundException extends RuntimeException {
    public SurveillancePlanNotFoundException(String message) {
        super(message);
    }
}
