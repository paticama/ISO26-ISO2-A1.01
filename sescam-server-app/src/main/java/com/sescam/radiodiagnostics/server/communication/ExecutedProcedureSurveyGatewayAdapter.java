package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.*;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryFilterDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureHistoryDTO;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Adapter over C7's patient-scoped history port; C8 does not depend on diagnostics persistence. */
public final class ExecutedProcedureSurveyGatewayAdapter implements ExecutedProcedureSurveyGateway {
    private final PatientHistoryService history;
    public ExecutedProcedureSurveyGatewayAdapter(PatientHistoryService history) { this.history = Objects.requireNonNull(history); }
    @Override public List<SurveyProcedureDTO> listExecutedProcedures(String patientId, String actorRole) {
        return history.listMyHistory(new DiagnosticHistoryFilterDTO(null, null, null), patientId, actorRole).items().stream()
                .map(item -> new SurveyProcedureDTO(item.executionId(), item.executedAt())).toList();
    }
    @Override public boolean isOwnExecutedProcedure(String patientId, String procedureId, String actorRole) {
        return listExecutedProcedures(patientId, actorRole).stream().anyMatch(p -> p.procedureId().equals(procedureId));
    }
}
