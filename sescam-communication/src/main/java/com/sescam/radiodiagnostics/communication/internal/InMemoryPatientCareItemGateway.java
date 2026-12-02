package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.common.communication.LinkableItemDTO;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientCareItemGateway;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Stand-in for the C5 (appointments) and C7 (procedures) adapters, with demo items per patient.
 */
public class InMemoryPatientCareItemGateway implements PatientCareItemGateway {

    private final Map<String, List<LinkableItemDTO>> itemsByPatient = Map.of(
            "PAT-DEMO-1", List.of(
                    new LinkableItemDTO(LinkedItemType.APPOINTMENT, "BKG-DEMO-1", LocalDate.of(2026, 11, 18),
                            "Chest X-ray"),
                    new LinkableItemDTO(LinkedItemType.PROCEDURE, "ORD-DEMO-XR", LocalDate.of(2026, 11, 20),
                            "Chest X-ray")),
            "PAT-DEMO-2", List.of(
                    new LinkableItemDTO(LinkedItemType.APPOINTMENT, "BKG-DEMO-2", LocalDate.of(2026, 11, 19),
                            "CT abdomen with contrast"),
                    new LinkableItemDTO(LinkedItemType.PROCEDURE, "ORD-DEMO-CT", LocalDate.of(2026, 11, 20),
                            "CT abdomen with contrast")));

    @Override
    public List<LinkableItemDTO> listRecentItems(String patientId) {
        return itemsByPatient.getOrDefault(patientId, List.of()).stream()
                .sorted(Comparator.comparing(LinkableItemDTO::date).reversed())
                .toList();
    }

    @Override
    public Optional<LinkableItemDTO> findPatientItem(String patientId, LinkedItemType type, String itemId) {
        return itemsByPatient.getOrDefault(patientId, List.of()).stream()
                .filter(i -> i.type() == type && i.itemId().equals(itemId))
                .findFirst();
    }
}
