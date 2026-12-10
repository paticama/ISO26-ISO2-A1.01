package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.Survey;
import java.util.List;
import java.util.Optional;

public interface SurveyRepository {
    Survey save(Survey survey);
    Optional<Survey> findByProcedureId(String procedureId);
    List<Survey> findAll();
}
