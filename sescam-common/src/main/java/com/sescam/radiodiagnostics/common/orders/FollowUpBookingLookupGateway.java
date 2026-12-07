package com.sescam.radiodiagnostics.common.orders;

import java.util.Optional;

/**
 * Outbound port from C4 (sescam-orders) to C5 (sescam-admissions) to resolve booked appointments
 * associated with a patient's surveillance follow-up (UC-PAT-04 A2).
 */
public interface FollowUpBookingLookupGateway {

    /**
     * Finds an existing booked or completed appointment for the given surveillance plan and patient.
     */
    Optional<LinkedAppointmentDTO> findBookingForFollowUp(String patientId, String planId, String planNumber);
}
