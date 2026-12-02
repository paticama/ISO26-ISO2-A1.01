package com.sescam.radiodiagnostics.common.communication;

/** Kind of item a patient incident can refer to (UC-PAT-05 step 3). */
public enum LinkedItemType {
    /** A booking of C5 admissions ({@code bookingId}). */
    APPOINTMENT,
    /** An executed procedure of C7 diagnostics ({@code executionId}). */
    PROCEDURE
}
