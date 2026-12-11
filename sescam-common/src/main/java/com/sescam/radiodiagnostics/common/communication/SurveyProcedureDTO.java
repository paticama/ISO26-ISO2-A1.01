package com.sescam.radiodiagnostics.common.communication;

import java.time.Instant;

/** An executed procedure that is eligible for a patient satisfaction survey. */
public record SurveyProcedureDTO(String procedureId, Instant executedAt) { }
