package com.sescam.radiodiagnostics.common.admissions;

/** Operational state of an appointment on the daily worklist (distinct from booking lifecycle status). */
public enum WorklistStatus {
    SCHEDULED,
    ARRIVED,
    IN_PROGRESS,
    COMPLETED,
    EXCEPTION
}
