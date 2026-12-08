package com.sescam.radiodiagnostics.common.orders;

/** Patient-facing lifecycle status of a planned periodic follow-up (UC-PAT-04 step 2). */
public enum PatientFollowUpStatus {
    PLANNED("Planned"),
    PENDING_BOOKING("Pending Booking"),
    BOOKED("Booked"),
    COMPLETED("Completed");

    private final String label;

    PatientFollowUpStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
