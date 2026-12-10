package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.*;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.internal.SurveyRules;
import com.sescam.radiodiagnostics.communication.repository.InMemorySurveyRepository;
import com.sescam.radiodiagnostics.communication.repository.SurveyRepository;
import com.sescam.radiodiagnostics.communication.service.SurveyServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;
import java.util.List;

@Configuration
public class PatientSurveyWiringConfig {
    @Bean public SurveyRepository surveyRepository() { return new InMemorySurveyRepository(); }
    @Bean public ExecutedProcedureSurveyGateway executedProcedureSurveyGateway(PatientHistoryService history) {
        return new ExecutedProcedureSurveyGatewayAdapter(history);
    }
    @Bean public SurveyRules surveyRules() { return new SurveyRules(); }
    @Bean public SurveyService surveyService(SurveyRepository repository, ExecutedProcedureSurveyGateway gateway,
            AccessControlService access, AuditService audit, SurveyRules rules) {
        // UC-ADM-01 may override these defaults once the survey configuration parameters are provisioned.
        List<SurveyQuestionDTO> questions = List.of(
                new SurveyQuestionDTO("overall", "How would you rate your overall experience?", true, 1, 5),
                new SurveyQuestionDTO("staff", "How would you rate the care received?", true, 1, 5),
                new SurveyQuestionDTO("waiting", "How would you rate the waiting time?", true, 1, 5));
        return new SurveyServiceImpl(repository, gateway, access, audit, questions, 30, rules, Clock.systemUTC());
    }
}
