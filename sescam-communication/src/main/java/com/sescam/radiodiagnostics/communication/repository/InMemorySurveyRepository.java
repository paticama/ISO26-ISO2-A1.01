package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.Survey;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Atomic in-memory repository; procedure id is the unique key preventing duplicate submissions. */
public final class InMemorySurveyRepository implements SurveyRepository {
    private final ConcurrentMap<String, Survey> byProcedure = new ConcurrentHashMap<>();
    @Override public Survey save(Survey survey) {
        if (byProcedure.putIfAbsent(survey.getProcedureId(), survey) != null) {
            throw new IllegalStateException("Survey already exists for procedure " + survey.getProcedureId());
        }
        return survey;
    }
    @Override public Optional<Survey> findByProcedureId(String procedureId) {
        return Optional.ofNullable(byProcedure.get(procedureId));
    }
    @Override public List<Survey> findAll() { return List.copyOf(byProcedure.values()); }
}
