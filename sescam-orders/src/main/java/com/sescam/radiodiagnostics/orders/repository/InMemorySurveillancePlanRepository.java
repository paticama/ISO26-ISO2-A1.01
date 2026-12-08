package com.sescam.radiodiagnostics.orders.repository;

import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemorySurveillancePlanRepository implements SurveillancePlanRepository {

    private final Map<String, SurveillancePlan> storage = new ConcurrentHashMap<>();

    @Override
    public SurveillancePlan save(SurveillancePlan plan) {
        storage.put(plan.getId(), plan);
        return plan;
    }

    @Override
    public Optional<SurveillancePlan> findById(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(storage.get(id));
    }

    @Override
    public List<SurveillancePlan> findByOrderedBy(String orderedBy) {
        return storage.values().stream()
                .filter(plan -> plan.getOrderedBy().equals(orderedBy))
                .sorted(Comparator.comparing(SurveillancePlan::getCreatedAt))
                .toList();
    }

    @Override
    public List<SurveillancePlan> findByPatientId(String patientId) {
        if (patientId == null) {
            return List.of();
        }
        return storage.values().stream()
                .filter(plan -> plan.getPatientId().equals(patientId))
                .sorted(Comparator.comparing(SurveillancePlan::getCreatedAt))
                .toList();
    }
}
