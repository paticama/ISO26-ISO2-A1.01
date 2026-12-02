package com.sescam.radiodiagnostics.common.orders;

/**
 * 3a of UC-PHY-02: the examination type is not eligible for periodic surveillance, so it cannot be configured for
 * recurrence. The client redirects to a single order (UC-PHY-01). HTTP 422.
 */
public class IneligibleSurveillanceExamException extends RuntimeException {

    private final String examTypeCode;

    public IneligibleSurveillanceExamException(String message, String examTypeCode) {
        super(message);
        this.examTypeCode = examTypeCode;
    }

    public String getExamTypeCode() {
        return examTypeCode;
    }
}
