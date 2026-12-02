package com.sescam.radiodiagnostics.common.communication;

import java.util.List;

/**
 * UC-PAT-05: Submit Incident Report. Offered by C8 {@code sescam-communication}.
 *
 * <p>Only patients use it, and only for themselves: the patient is the authenticated actor. Every submission,
 * listing and refusal is audited (NFR-11).
 */
public interface PatientIncidentService {

    /**
     * Step 2: categories and the patient's recent appointments and procedures.
     *
     * @throws UnauthorizedIncidentAccessException the actor is not a patient (403)
     */
    IncidentFormDataDTO getIncidentFormData(String actorId, String actorRole);

    /**
     * Steps 4-5 (+A2, A3): validates, checks that the linked item is the patient's own, stores the incident as
     * {@link PatientIncidentStatus#RECEIVED} with a tracking number and audits it.
     *
     * @throws UnauthorizedIncidentAccessException the actor is not a patient (403)
     * @throws InvalidIncidentDataException         data missing or invalid (400, {@code INVALID_INCIDENT_DATA})
     * @throws LinkedItemNotOwnedException          A3: the linked item is not the patient's own (403)
     */
    PatientIncidentDTO submitIncident(SubmitIncidentDTO request);

    /**
     * A4: the patient's incidents, most recent first, with status and staff response.
     *
     * @throws UnauthorizedIncidentAccessException the actor is not a patient (403)
     */
    List<PatientIncidentDTO> listMyIncidents(String actorId, String actorRole);
}
