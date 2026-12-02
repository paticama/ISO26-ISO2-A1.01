package com.sescam.radiodiagnostics.admissions.repository;

import com.sescam.radiodiagnostics.admissions.domain.WaitlistEntry;
import com.sescam.radiodiagnostics.common.admissions.WaitlistIntakeIssueDTO;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory waitlist storage, like the other C5 repositories until persistence is added. */
public class InMemoryWaitlistRepository implements WaitlistRepository {

    private final Map<String, WaitlistEntry> entriesById = new ConcurrentHashMap<>();
    private final Map<String, WaitlistIntakeIssueDTO> issuesByOrderId = new ConcurrentHashMap<>();

    @Override
    public WaitlistEntry save(WaitlistEntry entry) {
        entriesById.put(entry.getEntryId(), entry);
        return entry;
    }

    @Override
    public Optional<WaitlistEntry> findById(String entryId) {
        return Optional.ofNullable(entriesById.get(entryId));
    }

    @Override
    public Optional<WaitlistEntry> findByOrderId(String orderId) {
        return entriesById.values().stream()
                .filter(entry -> entry.getOrderId().equals(orderId))
                .findFirst();
    }

    @Override
    public List<WaitlistEntry> findActive() {
        return entriesById.values().stream().filter(WaitlistEntry::isActive).toList();
    }

    @Override
    public Optional<WaitlistEntry> findActiveByPatientAndExam(String patientId, String examTypeCode) {
        return entriesById.values().stream()
                .filter(WaitlistEntry::isActive)
                .filter(entry -> entry.getPatientId().equals(patientId))
                .filter(entry -> entry.getExamTypeCode().equalsIgnoreCase(examTypeCode))
                .findFirst();
    }

    @Override
    public void saveIntakeIssue(WaitlistIntakeIssueDTO issue) {
        issuesByOrderId.put(issue.orderId(), issue);
    }

    @Override
    public boolean hasIntakeIssue(String orderId) {
        return issuesByOrderId.containsKey(orderId);
    }

    /** Oldest first, so the view shows the issues in the order they were found. */
    @Override
    public List<WaitlistIntakeIssueDTO> findIntakeIssues() {
        return issuesByOrderId.values().stream()
                .sorted(Comparator.comparing(WaitlistIntakeIssueDTO::detectedAt)
                        .thenComparing(WaitlistIntakeIssueDTO::orderId))
                .toList();
    }
}
