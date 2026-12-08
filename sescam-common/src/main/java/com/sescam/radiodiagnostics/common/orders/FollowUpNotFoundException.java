package com.sescam.radiodiagnostics.common.orders;

/** Raised when a requested follow-up surveillance plan does not exist (UC-PAT-04 FOLLOW_UP_NOT_FOUND). */
public class FollowUpNotFoundException extends RuntimeException {

    private final String planId;

    public FollowUpNotFoundException(String planId, String message) {
        super(message);
        this.planId = planId;
    }

    public String getPlanId() {
        return planId;
    }
}
