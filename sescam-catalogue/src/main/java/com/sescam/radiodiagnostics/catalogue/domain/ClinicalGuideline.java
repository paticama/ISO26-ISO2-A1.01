package com.sescam.radiodiagnostics.catalogue.domain;

import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineStatus;

import java.time.LocalDate;
import java.util.Objects;

/**
 * Domain entity owned by C2 (sescam-catalogue): patient-facing clinical guideline linked to a surveillance protocol
 * (PLAN18-11 §3, UC-PAT-04).
 */
public record ClinicalGuideline(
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
    public static final String STANDARD_DISCLAIMER =
            "Informational patient guideline approved by SESCAM Radiodiagnostics. It does not replace clinical advice from your physician.";

    public ClinicalGuideline {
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
