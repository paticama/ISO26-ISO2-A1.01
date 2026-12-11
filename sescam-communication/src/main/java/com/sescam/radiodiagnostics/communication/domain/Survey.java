package com.sescam.radiodiagnostics.communication.domain;

import com.sescam.radiodiagnostics.common.communication.SurveyResponseDTO;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/** Persisted survey response. Patient identity is private to C8 and omitted from outward aggregate DTOs. */
public final class Survey {
    private final String surveyId;
    private final String patientId;
    private final String procedureId;
    private final Map<String, Integer> ratings;
    private final String comment;
    private final Instant submittedAt;

    public Survey(String surveyId, String patientId, String procedureId, Map<String, Integer> ratings,
                  String comment, Instant submittedAt) {
        this.surveyId = Objects.requireNonNull(surveyId);
        this.patientId = Objects.requireNonNull(patientId);
        this.procedureId = Objects.requireNonNull(procedureId);
        this.ratings = Map.copyOf(Objects.requireNonNull(ratings));
        this.comment = comment;
        this.submittedAt = Objects.requireNonNull(submittedAt);
    }
    public String getSurveyId() { return surveyId; }
    public String getPatientId() { return patientId; }
    public String getProcedureId() { return procedureId; }
    public Map<String, Integer> getRatings() { return ratings; }
    public String getComment() { return comment; }
    public Instant getSubmittedAt() { return submittedAt; }
    public SurveyResponseDTO toDTO() { return new SurveyResponseDTO(surveyId, procedureId, submittedAt); }
}
