package com.sescam.radiodiagnostics.catalogue.service;

import com.sescam.radiodiagnostics.catalogue.domain.ClinicalGuideline;
import com.sescam.radiodiagnostics.catalogue.repository.ClinicalGuidelineRepository;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineService;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineNotFoundException;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineStatus;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * C2 (sescam-catalogue) implementation of {@link ClinicalGuidelineService}.
 *
 * <p>Exposes only the current {@link GuidelineStatus#PUBLISHED} version of each guideline group; draft,
 * superseded, and withdrawn versions are filtered out (UC-PAT-04 A4).
 */
public class ClinicalGuidelineServiceImpl implements ClinicalGuidelineService {

    private final ClinicalGuidelineRepository repository;

    public ClinicalGuidelineServiceImpl(ClinicalGuidelineRepository repository) {
        this.repository = Objects.requireNonNull(repository, "repository must not be null");
    }

    @Override
    public List<ClinicalGuidelineSummaryDTO> listPublishedGuidelinesForProtocol(String surveillanceProtocol) {
        if (surveillanceProtocol == null || surveillanceProtocol.isBlank()) {
            return List.of();
        }
        String normalized = normalize(surveillanceProtocol);
        return currentPublishedByGroup().values().stream()
                .filter(e -> normalize(e.protocolKey()).equals(normalized))
                .sorted(Comparator.comparing(ClinicalGuideline::publishedDate, Comparator.reverseOrder())
                        .thenComparing(ClinicalGuideline::guidelineId))
                .map(ClinicalGuideline::toSummary)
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
                .map(ClinicalGuideline::toDTO)
                .orElseThrow(() -> new GuidelineNotFoundException(id,
                        "Clinical guideline '" + id + "' is not available or is no longer published."));
    }

    private Map<String, ClinicalGuideline> currentPublishedByGroup() {
        Map<String, ClinicalGuideline> latestByGroup = new LinkedHashMap<>();
        repository.findAll().stream()
                .filter(e -> e.status() == GuidelineStatus.PUBLISHED)
                .sorted(Comparator.comparing(ClinicalGuideline::publishedDate, Comparator.reverseOrder())
                        .thenComparing(ClinicalGuideline::version, Comparator.reverseOrder()))
                .forEach(entry -> latestByGroup.putIfAbsent(entry.groupKey(), entry));
        return latestByGroup;
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }
}
