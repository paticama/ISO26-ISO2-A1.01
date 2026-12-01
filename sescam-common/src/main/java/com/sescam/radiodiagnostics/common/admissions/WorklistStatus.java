package com.sescam.radiodiagnostics.common.admissions;

/** Operational status of a worklist entry, separate from the booking lifecycle. */
public enum WorklistStatus {
    SCHEDULED,
    ARRIVED,
    IN_PROGRESS,
    COMPLETED,
    EXCEPTION
}
