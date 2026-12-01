package com.sescam.radiodiagnostics.common.admissions;

/** Explicit error codes of UC-AAD-03. Nothing is promoted or removed silently: every refusal has a code. */
public enum WaitlistErrorCode {
    /** A1: the patient already has an active entry for the same examination (HTTP 409). */
    DUPLICATE_WAITLIST_ENTRY,
    /** A2: the entry has no priority, so it cannot be confirmed or promoted (HTTP 409). */
    MISSING_PRIORITY,
    /** The entry is not in a state that allows the operation, or its version is stale (HTTP 409). */
    INVALID_REQUEST_STATE,
    /** A4: there is no compatible slot for the modality; the request keeps waiting (HTTP 409). */
    CAPACITY_UNAVAILABLE,
    /** A5: the role of the actor cannot operate the waitlist (HTTP 403). */
    UNAUTHORIZED_OPERATION,
    /** Missing or invalid input: reason, new priority, patient or examination data (HTTP 400). */
    INVALID_WAITLIST_DATA,
    /** The waitlist entry does not exist (HTTP 404). */
    WAITLIST_ENTRY_NOT_FOUND
}
