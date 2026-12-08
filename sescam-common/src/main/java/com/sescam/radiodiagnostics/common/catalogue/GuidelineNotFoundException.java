package com.sescam.radiodiagnostics.common.catalogue;

/** Raised when a requested clinical guideline does not exist or is not currently published (UC-PAT-04 A4). */
public class GuidelineNotFoundException extends RuntimeException {

    private final String guidelineId;

    public GuidelineNotFoundException(String guidelineId, String message) {
        super(message);
        this.guidelineId = guidelineId;
    }

    public String getGuidelineId() {
        return guidelineId;
    }
}
