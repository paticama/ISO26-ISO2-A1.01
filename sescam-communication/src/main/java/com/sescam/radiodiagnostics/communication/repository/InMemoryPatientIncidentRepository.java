package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.PatientIncident;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryPatientIncidentRepository implements PatientIncidentRepository {

    private final Map<String, PatientIncident> byId = new ConcurrentHashMap<>();

    @Override
    public PatientIncident save(PatientIncident incident) {
        if (byId.putIfAbsent(incident.getIncidentId(), incident) != null) {
            throw new IllegalStateException("Incident already stored: " + incident.getIncidentId());
        }
        return incident;
    }

    @Override
    public List<PatientIncident> findByPatientId(String patientId) {
        return byId.values().stream()
                .filter(i -> i.getPatientId().equals(patientId))
                .sorted(Comparator.comparing(PatientIncident::getSubmittedAt).reversed())
                .toList();
    }

    @Override
    public long count() {
        return byId.size();
    }
}
