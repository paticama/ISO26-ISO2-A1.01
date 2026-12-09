package com.sescam.radiodiagnostics.catalogue.repository;

import com.sescam.radiodiagnostics.catalogue.domain.ClinicalGuideline;

import java.util.List;

/** Repository of versioned clinical guidelines owned by C2 (sescam-catalogue). */
public interface ClinicalGuidelineRepository {

    List<ClinicalGuideline> findAll();
}
