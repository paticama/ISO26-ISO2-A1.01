package com.sescam.radiodiagnostics.common.communication;

import java.util.List;

/** Reads only the authenticated patient's own completed procedures; the adapter hides the diagnostics module. */
public interface ExecutedProcedureSurveyGateway {
    List<SurveyProcedureDTO> listExecutedProcedures(String patientId, String actorRole);
    boolean isOwnExecutedProcedure(String patientId, String procedureId, String actorRole);
}
