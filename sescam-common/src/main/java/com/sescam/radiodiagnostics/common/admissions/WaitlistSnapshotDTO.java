package com.sescam.radiodiagnostics.common.admissions;

import java.util.List;

/**
 * What Admissions Staff see when they open the waitlist (UC-AAD-03 steps 1-3): the active entries in queue order
 * and the pending requests that could not enter the waitlist (A1).
 */
public record WaitlistSnapshotDTO(
        List<WaitlistEntryDTO> entries,
        List<WaitlistIntakeIssueDTO> intakeIssues
) {
    public WaitlistSnapshotDTO {
        entries = entries == null ? List.of() : List.copyOf(entries);
        intakeIssues = intakeIssues == null ? List.of() : List.copyOf(intakeIssues);
    }
}
