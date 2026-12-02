package com.sescam.radiodiagnostics.common.admissions;

/**
 * UC-AAD-03 Manage Waitlist and Priority: public contract of the waitlist (C5 sescam-admissions).
 * Every method first checks that the actor may operate the waitlist (A5) and audits what it does.
 */
public interface WaitlistService {

    /**
     * Step 2 (intake): validates the pending requests that are not in the waitlist yet and adds the valid ones.
     * A1 duplicates and invalid requests are recorded as intake issues; A2 requests without priority are added
     * as INCOMPLETE. Each order is processed once, so calling it again changes nothing for known orders.
     *
     * @return number of new entries added to the waitlist
     */
    int receivePendingRequests(String actorId, String actorRole);

    /**
     * Steps 1 and 3: read-only view of the active entries ordered by priority and waiting time, with their queue
     * positions, plus the intake issues (A1). It does not change the waitlist.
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
