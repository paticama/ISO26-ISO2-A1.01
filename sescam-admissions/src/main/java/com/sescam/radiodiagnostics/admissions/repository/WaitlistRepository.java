package com.sescam.radiodiagnostics.admissions.repository;

import com.sescam.radiodiagnostics.admissions.domain.WaitlistEntry;
import com.sescam.radiodiagnostics.common.admissions.WaitlistIntakeIssueDTO;

import java.util.List;
import java.util.Optional;

/** Storage of the UC-AAD-03 waitlist entries and of the pending requests that could not enter it. */
public interface WaitlistRepository {

    WaitlistEntry save(WaitlistEntry entry);

    Optional<WaitlistEntry> findById(String entryId);

    /** Any entry (active or not) created for this order; used so an order enters the waitlist only once. */
    Optional<WaitlistEntry> findByOrderId(String orderId);

    /** Entries still in the waitlist (WAITING, CONFIRMED, INCOMPLETE), in no particular order. */
    List<WaitlistEntry> findActive();

    /** A1: the active entry of this patient for this examination type, if there is one. */
    Optional<WaitlistEntry> findActiveByPatientAndExam(String patientId, String examTypeCode);

    void saveIntakeIssue(WaitlistIntakeIssueDTO issue);

    boolean hasIntakeIssue(String orderId);

    List<WaitlistIntakeIssueDTO> findIntakeIssues();
}
