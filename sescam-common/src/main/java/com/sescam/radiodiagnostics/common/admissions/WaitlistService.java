package com.sescam.radiodiagnostics.common.admissions;

/**
 * UC-AAD-03 Manage Waitlist and Priority: public contract of the waitlist (C5 sescam-admissions).
 * Every method first checks that the actor may operate the waitlist (A5) and audits what it does.
 */
public interface WaitlistService {

    /**
     * Steps 1-3: receives the new pending requests (A1 duplicates and A2 missing priority are handled here) and
     * returns the active entries ordered by priority and waiting time, with their queue positions.
     *
     * @param modality optional display filter; null or blank returns every modality
     */
    WaitlistSnapshotDTO getWaitlist(String modality, String actorId, String actorRole);

    /** Step 4: Admissions Staff confirm a WAITING entry after reviewing its priority and position. */
    WaitlistEntryDTO confirmEntry(WaitlistActionRequestDTO request);

    /** Step 4 / A3: authorized priority correction with a reason; the previous value is kept in the history. */
    WaitlistEntryDTO correctPriority(CorrectPriorityRequestDTO request);

    /** Auditable removal of an active entry; the reason is mandatory. */
    WaitlistEntryDTO removeEntry(WaitlistActionRequestDTO request);

    /** Steps 6-7: transfers a CONFIRMED entry to the booking workflow (UC-AAD-05), keeping its priority (A4). */
    WaitlistEntryDTO transferToBooking(WaitlistActionRequestDTO request);
}
