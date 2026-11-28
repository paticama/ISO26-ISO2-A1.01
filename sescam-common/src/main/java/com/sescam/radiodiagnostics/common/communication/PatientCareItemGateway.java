package com.sescam.radiodiagnostics.common.communication;

import java.util.List;
import java.util.Optional;

/**
 * Inbound port of C8: the patient's appointments (C5 admissions) and procedures (C7 diagnostics) that an incident
 * can refer to. C8 only reads them (ADR-014). Until those modules offer an adapter, the server wires a stand-in.
 */
public interface PatientCareItemGateway {

    /** The patient's recent appointments and procedures, most recent first (may be empty). */
    List<LinkableItemDTO> listRecentItems(String patientId);

    /**
     * The item if it exists <b>and</b> belongs to this patient; empty otherwise, so a refusal never tells whether
     * another patient's item exists (A3).
     */
    Optional<LinkableItemDTO> findPatientItem(String patientId, LinkedItemType type, String itemId);
}
