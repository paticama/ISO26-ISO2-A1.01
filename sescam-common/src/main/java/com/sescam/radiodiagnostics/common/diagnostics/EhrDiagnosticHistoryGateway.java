package com.sescam.radiodiagnostics.common.diagnostics;

import java.util.List;

/** Read-only outbound port to C9 (Hospital EHR) for synchronized diagnostic reports (UC-PAT-02). */
public interface EhrDiagnosticHistoryGateway {

    /** Returns synchronized finalized reports for the given patient, or throws {@link EhrUnavailableException}. */
    List<PatientDiagnosticReportDTO> findExternalReports(String patientId);
}
