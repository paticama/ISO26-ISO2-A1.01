package com.sescam.radiodiagnostics.diagnostics.internal;

import com.sescam.radiodiagnostics.common.diagnostics.EhrDiagnosticHistoryGateway;
import com.sescam.radiodiagnostics.common.diagnostics.PatientDiagnosticReportDTO;

import java.util.List;

/** Stand-in EHR gateway until C9 (sescam-integration) exposes synchronized report retrieval. */
public class NoOpEhrDiagnosticHistoryGateway implements EhrDiagnosticHistoryGateway {

    @Override
    public List<PatientDiagnosticReportDTO> findExternalReports(String patientId) {
        return List.of();
    }
}
