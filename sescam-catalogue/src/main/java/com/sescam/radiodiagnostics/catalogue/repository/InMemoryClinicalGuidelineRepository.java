package com.sescam.radiodiagnostics.catalogue.repository;

import com.sescam.radiodiagnostics.catalogue.domain.ClinicalGuideline;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineStatus;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * In-memory guideline repository seeded with versioned patient-facing guidelines for standard SESCAM protocols.
 */
public class InMemoryClinicalGuidelineRepository implements ClinicalGuidelineRepository {

    private final List<ClinicalGuideline> entries;

    public InMemoryClinicalGuidelineRepository() {
        this(defaultEntries());
    }

    public InMemoryClinicalGuidelineRepository(List<ClinicalGuideline> entries) {
        this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    }

    @Override
    public List<ClinicalGuideline> findAll() {
        return entries;
    }

    private static List<ClinicalGuideline> defaultEntries() {
        String disclaimer = ClinicalGuideline.STANDARD_DISCLAIMER;
        return List.of(
                new ClinicalGuideline(
                        "GL-PN-1", "pulmonary-nodule", "Pulmonary nodule surveillance",
                        "Patient Guide to Pulmonary Nodule Follow-up", "1.0",
                        LocalDate.of(2025, 6, 1), GuidelineStatus.PUBLISHED,
                        "Superseded v1.0 content.", disclaimer),
                new ClinicalGuideline(
                        "GL-PN-2", "pulmonary-nodule", "Pulmonary nodule surveillance",
                        "Patient Guide to Pulmonary Nodule Follow-up", "2.0",
                        LocalDate.of(2026, 9, 15), GuidelineStatus.PUBLISHED,
                        "Periodic chest imaging monitors small pulmonary nodules over time to verify stability. "
                                + "Bring prior external studies if performed outside SESCAM and inform staff of any new respiratory symptoms.",
                        disclaimer),
                new ClinicalGuideline(
                        "GL-PN-OLD", "pulmonary-nodule-legacy", "Pulmonary nodule surveillance",
                        "Retired Pulmonary Screening Pamphlet", "1.1",
                        LocalDate.of(2025, 11, 1), GuidelineStatus.WITHDRAWN,
                        "Withdrawn content.", disclaimer),
                new ClinicalGuideline(
                        "GL-PN-DRAFT", "pulmonary-nodule-draft", "Pulmonary nodule surveillance",
                        "Upcoming Pulmonary Follow-up Draft", "3.0-draft",
                        LocalDate.of(2026, 12, 1), GuidelineStatus.DRAFT,
                        "Internal draft content.", disclaimer),
                new ClinicalGuideline(
                        "GL-ONC-1", "oncological-restaging", "Oncological restaging",
                        "Preparing for Periodic Oncological Restaging Scans", "1.2",
                        LocalDate.of(2026, 8, 10), GuidelineStatus.PUBLISHED,
                        "Restaging scans compare your current study against your baseline examination. "
                                + "If intravenous contrast is scheduled, follow the 6-hour fasting instruction and stay well hydrated.",
                        disclaimer),
                new ClinicalGuideline(
                        "GL-SCR-1", "periodic-screening", "Periodic screening",
                        "What to Expect During Periodic Screening Checkups", "1.0",
                        LocalDate.of(2026, 7, 1), GuidelineStatus.PUBLISHED,
                        "Routine screening examinations are scheduled at regular intervals. "
                                + "Arrive 15 minutes before your booked slot and review any exam-specific preparation instructions.",
                        disclaimer)
        );
    }
}
