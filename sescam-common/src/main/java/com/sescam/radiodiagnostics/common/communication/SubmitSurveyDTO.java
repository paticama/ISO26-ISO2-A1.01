package com.sescam.radiodiagnostics.common.communication;

import java.util.Map;

/** Submitted values are keyed by configured question id; actor identity is supplied by the authenticated boundary. */
public record SubmitSurveyDTO(String procedureId, Map<String, Integer> ratings, String comment,
                              String actorId, String actorRole) {
    public SubmitSurveyDTO {
        ratings = ratings == null ? Map.of() : Map.copyOf(ratings);
    }
}
