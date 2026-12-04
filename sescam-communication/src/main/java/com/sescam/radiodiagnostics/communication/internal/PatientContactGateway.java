package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.communication.domain.PatientContactProfile;

/** Outbound port to C6 (sescam-patients) for contact channels and patient preferences. */
public interface PatientContactGateway {

    PatientContactProfile getContactProfile(String patientId);
}
