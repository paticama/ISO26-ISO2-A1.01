package com.sescam.radiodiagnostics.orders.internal;

import com.sescam.radiodiagnostics.common.orders.FollowUpBookingLookupGateway;
import com.sescam.radiodiagnostics.common.orders.LinkedAppointmentDTO;

import java.util.Optional;

/** Stand-in booking lookup used in standalone C4 tests when C5 is not wired. */
public class NoOpFollowUpBookingLookupGateway implements FollowUpBookingLookupGateway {

    @Override
    public Optional<LinkedAppointmentDTO> findBookingForFollowUp(String patientId, String planId, String planNumber) {
        return Optional.empty();
    }
}
