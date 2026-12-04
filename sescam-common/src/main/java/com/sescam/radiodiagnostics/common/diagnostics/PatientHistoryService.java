package com.sescam.radiodiagnostics.common.diagnostics;

/**
 * Public read-only contract of C7 (sescam-diagnostics v1.2.0) for UC-PAT-02:
 * Consult My Diagnostic History and Reports.
 */
public interface PatientHistoryService {

    /** Steps 1-3 (+A1, A4): lists the authenticated patient's completed procedures in reverse chronological order. */
    DiagnosticHistoryResultDTO listMyHistory(DiagnosticHistoryFilterDTO filter, String actorId, String actorRole);

    /** Steps 4-6 (+A2, A3, A4, A5): returns procedure details and finalized/amended report (never drafts). */
    PatientProcedureDetailDTO getProcedureDetail(String executionId, String actorId, String actorRole);
}
