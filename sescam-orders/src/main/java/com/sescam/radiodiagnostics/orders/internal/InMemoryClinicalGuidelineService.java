package com.sescam.radiodiagnostics.orders.internal;

import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineService;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineNotFoundException;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineStatus;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Stand-in implementation of C2's {@link ClinicalGuidelineService} seeded with versioned patient-facing guidelines
 * for standard surveillance protocols (UC-PAT-04).
 *
 * <p>Only the current {@link GuidelineStatus#PUBLISHED} version of each guideline group is exposed; draft,
 * superseded, and withdrawn guidelines are filtered out (A4).
 */
public class InMemoryClinicalGuidelineService implements ClinicalGuidelineService {

    public static final String STANDARD_DISCLAIMER =
            "Informational patient guideline approved by SESCAM Radiodiagnostics. It does not replace clinical advice from your physician.";

    /** Internal guideline record supporting multiple versions and lifecycle statuses (A4). */
    public record ClinicalGuidelineEntry(
            String guidelineId,
            String groupKey,
            String protocolKey,
            String title,
            String version,
            LocalDate publishedDate,
            GuidelineStatus status,
            String content,
            String disclaimer
    ) {
        public ClinicalGuidelineEntry {
            Objects.requireNonNull(guidelineId, "guidelineId");
            Objects.requireNonNull(groupKey, "groupKey");
            Objects.requireNonNull(protocolKey, "protocolKey");
            Objects.requireNonNull(title, "title");
            Objects.requireNonNull(version, "version");
            Objects.requireNonNull(publishedDate, "publishedDate");
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(content, "content");
        }

        public ClinicalGuidelineSummaryDTO toSummary() {
            return new ClinicalGuidelineSummaryDTO(guidelineId, protocolKey, title, version, publishedDate);
        }

        public ClinicalGuidelineDTO toDTO() {
            return new ClinicalGuidelineDTO(guidelineId, protocolKey, title, version, publishedDate, content,
                    disclaimer == null || disclaimer.isBlank() ? STANDARD_DISCLAIMER : disclaimer);
        }
    }

    private final List<ClinicalGuidelineEntry> entries;

    public InMemoryClinicalGuidelineService() {
        this(defaultEntries());
    }

    public InMemoryClinicalGuidelineService(List<ClinicalGuidelineEntry> entries) {
        this.entries = List.copyOf(Objects.requireNonNull(entries, "entries"));
    }

    @Override
    public List<ClinicalGuidelineSummaryDTO> listPublishedGuidelinesForProtocol(String surveillanceProtocol) {
        if (surveillanceProtocol == null || surveillanceProtocol.isBlank()) {
            return List.of();
        }
        String normalized = normalize(surveillanceProtocol);
        return currentPublishedByGroup().values().stream()
                .filter(e -> normalize(e.protocolKey()).equals(normalized))
                .sorted(Comparator.comparing(ClinicalGuidelineEntry::publishedDate).reversed()
                        .thenComparing(ClinicalGuidelineEntry::guidelineId))
                .map(ClinicalGuidelineEntry::toSummary)
                .toList();
    }

    @Override
    public ClinicalGuidelineDTO getPublishedGuideline(String guidelineId) {
        if (guidelineId == null || guidelineId.isBlank()) {
            throw new GuidelineNotFoundException(guidelineId, "Clinical guideline identifier is required.");
        }
        String id = guidelineId.trim();
        return currentPublishedByGroup().values().stream()
                .filter(e -> e.guidelineId().equals(id))
                .findFirst()
                .map(ClinicalGuidelineEntry::toDTO)
                .orElseThrow(() -> new GuidelineNotFoundException(id,
                        "Clinical guideline '" + id + "' is not available or is no longer published."));
    }

    /**
     * Resolves the current published version per guideline group: excludes DRAFT and WITHDRAWN entries,
     * and keeps only the most recently published version for each groupKey (A4).
     */
    private Map<String, ClinicalGuidelineEntry> currentPublishedByGroup() {
        Map<String, ClinicalGuidelineEntry> latestByGroup = new LinkedHashMap<>();
        entries.stream()
                .filter(e -> e.status() == GuidelineStatus.PUBLISHED)
                .sorted(Comparator.comparing(ClinicalGuidelineEntry::publishedDate, Comparator.reverseOrder())
                        .thenComparing(ClinicalGuidelineEntry::version, Comparator.reverseOrder()))
                .forEach(entry -> latestByGroup.putIfAbsent(entry.groupKey(), entry));
        return latestByGroup;
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private static List<ClinicalGuidelineEntry> defaultEntries() {
        return List.of(
                new ClinicalGuidelineEntry(
                        "GL-PN-1", "pulmonary-nodule", "Pulmonary nodule surveillance",
                        "Patient Guide to Pulmonary Nodule Follow-up", "1.0",
                        LocalDate.of(2025, 6, 1), GuidelineStatus.PUBLISHED,
                        "Superseded v1.0 content.", STANDARD_DISCLAIMER),
                new ClinicalGuidelineEntry(
                        "GL-PN-2", "pulmonary-nodule", "Pulmonary nodule surveillance",
                        "Patient Guide to Pulmonary Nodule Follow-up", "2.0",
                        LocalDate.of(2026, 9, 15), GuidelineStatus.PUBLISHED,
                        "Periodic chest imaging monitors small pulmonary nodules over time to verify stability. "
                                + "Bring prior external studies if performed outside SESCAM and inform staff of any new respiratory symptoms.",
                        STANDARD_DISCLAIMER),
                new ClinicalGuidelineEntry(
                        "GL-PN-OLD", "pulmonary-nodule-legacy", "Pulmonary nodule surveillance",
                        "Retired Pulmonary Screening Pamphlet", "1.1",
                        LocalDate.of(2025, 11, 1), GuidelineStatus.WITHDRAWN,
                        "Withdrawn content.", STANDARD_DISCLAIMER),
                new ClinicalGuidelineEntry(
                        "GL-PN-DRAFT", "pulmonary-nodule-draft", "Pulmonary nodule surveillance",
                        "Upcoming Pulmonary Follow-up Draft", "3.0-draft",
                        LocalDate.of(2026, 12, 1), GuidelineStatus.DRAFT,
                        "Internal draft content.", STANDARD_DISCLAIMER),
                new ClinicalGuidelineEntry(
                        "GL-ONC-1", "oncological-restaging", "Oncological restaging",
                        "Preparing for Periodic Oncological Restaging Scans", "1.2",
                        LocalDate.of(2026, 8, 10), GuidelineStatus.PUBLISHED,
                        "Restaging scans compare your current study against your baseline examination. "
                                + "If intravenous contrast is scheduled, follow the 6-hour fasting instruction and stay well hydrated.",
                        STANDARD_DISCLAIMER),
                new ClinicalGuidelineEntry(
                        "GL-SCR-1", "periodic-screening", "Periodic screening",
                        "What to Expect During Periodic Screening Checkups", "1.0",
                        LocalDate.of(2026, 7, 1), GuidelineStatus.PUBLISHED,
                        "Routine screening examinations are scheduled at regular intervals. "
                                + "Arrive 15 minutes before your booked slot and review any exam-specific preparation instructions.",
                        STANDARD_DISCLAIMER)
        );
    }
}
