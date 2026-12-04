package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.communication.domain.PatientContactProfile;

import java.util.Set;

/** Stand-in contact gateway used in standalone module tests when C6 is not wired. */
public class NoOpPatientContactGateway implements PatientContactGateway {

    @Override
    public PatientContactProfile getContactProfile(String patientId) {
        return new PatientContactProfile(
                patientId,
                patientId.toLowerCase() + "@patient.sescam.local",
                "+34600000000",
                PreferredNotificationChannel.EMAIL,
                false,
                Set.of()
        );
    }
}
