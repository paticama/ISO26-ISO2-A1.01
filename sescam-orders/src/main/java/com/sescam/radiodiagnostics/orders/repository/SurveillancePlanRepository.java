package com.sescam.radiodiagnostics.orders.repository;

import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;

import java.util.List;
import java.util.Optional;

public interface SurveillancePlanRepository {

    SurveillancePlan save(SurveillancePlan plan);

    Optional<SurveillancePlan> findById(String id);

    /** Plans prescribed by one physician, oldest first. */
    List<SurveillancePlan> findByOrderedBy(String orderedBy);

    /** Plans belonging to one patient (UC-PAT-04), oldest first. */
    List<SurveillancePlan> findByPatientId(String patientId);
}
