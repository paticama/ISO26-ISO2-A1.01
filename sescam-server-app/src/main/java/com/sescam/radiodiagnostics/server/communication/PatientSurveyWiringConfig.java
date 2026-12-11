package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.catalogue.CatalogueService;
import com.sescam.radiodiagnostics.common.communication.*;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.internal.SurveyRules;
import com.sescam.radiodiagnostics.communication.repository.InMemorySurveyRepository;
import com.sescam.radiodiagnostics.communication.repository.SurveyRepository;
import com.sescam.radiodiagnostics.communication.service.SurveyServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;

@Configuration
public class PatientSurveyWiringConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(PatientSurveyWiringConfig.class);
    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");
    private static final List<SurveyQuestionDTO> DEFAULT_QUESTIONS = List.of(
            new SurveyQuestionDTO("overall", "How would you rate your overall experience?", true, 1, 5),
            new SurveyQuestionDTO("staff", "How would you rate the care received?", true, 1, 5),
            new SurveyQuestionDTO("waiting", "How would you rate the waiting time?", true, 1, 5));

    @Bean public SurveyRepository surveyRepository() { return new InMemorySurveyRepository(); }
    @Bean public ExecutedProcedureSurveyGateway executedProcedureSurveyGateway(PatientHistoryService history) {
        return new ExecutedProcedureSurveyGatewayAdapter(history);
    }
    @Bean public SurveyRules surveyRules() { return new SurveyRules(); }
    @Bean public SurveyService surveyService(SurveyRepository repository, ExecutedProcedureSurveyGateway gateway,
            AccessControlService access, AuditService audit, SurveyRules rules, CatalogueService catalogue) {
        int answerWindowDays = readPositiveInt(catalogue, "survey.answer.window.days", 30);
        List<SurveyQuestionDTO> questions = readQuestions(catalogue);
        return new SurveyServiceImpl(repository, gateway, access, audit, questions, answerWindowDays, rules, Clock.system(MADRID));
    }

    /** Configure as semicolon-separated records: {@code id|prompt|required|minRating|maxRating}. */
    private static List<SurveyQuestionDTO> readQuestions(CatalogueService catalogue) {
        String configured = readParameter(catalogue, "survey.questions");
        if (configured == null || configured.isBlank()) return DEFAULT_QUESTIONS;
        try {
            List<SurveyQuestionDTO> parsed = java.util.Arrays.stream(configured.split(";"))
                    .map(String::trim).filter(value -> !value.isEmpty()).map(value -> {
                        String[] fields = value.split("\\|", -1);
                        if (fields.length != 5 || fields[0].isBlank() || fields[1].isBlank()) {
                            throw new IllegalArgumentException("Invalid survey.questions entry");
                        }
                        String required = fields[2].trim();
                        if (!required.equalsIgnoreCase("true") && !required.equalsIgnoreCase("false")) {
                            throw new IllegalArgumentException("Invalid required flag");
                        }
                        int min = Integer.parseInt(fields[3].trim());
                        int max = Integer.parseInt(fields[4].trim());
                        if (min < 1 || max > 5 || min > max) {
                            throw new IllegalArgumentException("Rating limits must be within 1..5");
                        }
                        return new SurveyQuestionDTO(fields[0].trim(), fields[1].trim(),
                                Boolean.parseBoolean(required), min, max);
                    }).toList();
            if (parsed.isEmpty() || parsed.stream().map(SurveyQuestionDTO::questionId).distinct().count() != parsed.size()) {
                LOGGER.warn("Invalid survey.questions configuration; using the default questionnaire");
                return DEFAULT_QUESTIONS;
            }
            return parsed;
        } catch (RuntimeException invalidConfiguration) {
            LOGGER.warn("Invalid survey.questions configuration; using the default questionnaire", invalidConfiguration);
            return DEFAULT_QUESTIONS;
        }
    }

    private static int readPositiveInt(CatalogueService catalogue, String key, int fallback) {
        try {
            int value = Integer.parseInt(readParameter(catalogue, key));
            return value > 0 ? value : fallback;
        } catch (RuntimeException ignored) {
            return fallback;
        }
    }

    private static String readParameter(CatalogueService catalogue, String key) {
        try {
            return catalogue.getParameter(key, "communication-system", "ADMINISTRATOR").currentValue();
        } catch (RuntimeException unavailable) {
            return null;
        }
    }
}
