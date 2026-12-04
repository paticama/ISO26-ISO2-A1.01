package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.common.communication.PatientIncidentEventPublisher;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentReportedEvent;

/**
 * Stand-in until a staff-side consumer of patient incidents exists: publishes nothing.
 */
public class NoOpPatientIncidentEventPublisher implements PatientIncidentEventPublisher {

    @Override
    public void publishIncidentReported(PatientIncidentReportedEvent event) {
        // intentionally empty
    }
}
