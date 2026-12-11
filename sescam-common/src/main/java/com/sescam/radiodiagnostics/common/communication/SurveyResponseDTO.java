package com.sescam.radiodiagnostics.common.communication;

import java.time.Instant;

/** Confirmation of one answer; patient identity is deliberately not exposed by analytics contracts. */
public record SurveyResponseDTO(String surveyId, String procedureId, Instant submittedAt) { }
