package com.sescam.radiodiagnostics.common.communication;

/**
 * Outbound port of C8 for the hand-off "incident reported" -> reviewing staff (ADR-014).
 * Until a subscriber exists, the server wires a no-op implementation.
 */
public interface PatientIncidentEventPublisher {
    void publishIncidentReported(PatientIncidentReportedEvent event);
}
