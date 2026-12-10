package com.sescam.radiodiagnostics.communication.service;

import com.sescam.radiodiagnostics.common.communication.*;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.domain.Survey;
import com.sescam.radiodiagnostics.communication.internal.SurveyRules;
import com.sescam.radiodiagnostics.communication.repository.SurveyRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Server implementation of UC-PAT-06 with role checks, ownership/window enforcement and audited access. */
public final class SurveyServiceImpl implements SurveyService {
    private final SurveyRepository repository;
    private final ExecutedProcedureSurveyGateway procedureGateway;
    private final AccessControlService access;
    private final AuditService audit;
    private final List<SurveyQuestionDTO> questions;
    private final int answerWindowDays;
    private final SurveyRules rules;
    private final Clock clock;

    public SurveyServiceImpl(SurveyRepository repository, ExecutedProcedureSurveyGateway procedureGateway,
            AccessControlService access, AuditService audit, List<SurveyQuestionDTO> questions,
            int answerWindowDays, SurveyRules rules, Clock clock) {
        this.repository = Objects.requireNonNull(repository);
        this.procedureGateway = Objects.requireNonNull(procedureGateway);
        this.access = Objects.requireNonNull(access);
        this.audit = Objects.requireNonNull(audit);
        this.questions = List.copyOf(questions);
        if (answerWindowDays < 1) throw new IllegalArgumentException("answerWindowDays must be positive");
        this.answerWindowDays = answerWindowDays;
        this.rules = Objects.requireNonNull(rules);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override public List<SurveyProcedureDTO> listPendingSurveys(String actorId, String actorRole) {
        authorizePatient(actorId, actorRole);
        String patient = actorId.trim();
        List<SurveyProcedureDTO> pending = procedureGateway.listExecutedProcedures(patient, actorRole).stream()
                .filter(p -> withinWindow(p.executedAt()))
                .filter(p -> repository.findByProcedureId(p.procedureId()).isEmpty())
                .sorted(Comparator.comparing(SurveyProcedureDTO::executedAt).reversed()).toList();
        // Clinical results are not returned unless their access has been recorded successfully.
        record("PATIENT_SURVEYS_LISTED", patient, "count=" + pending.size());
        return pending;
    }

    @Override public List<SurveyProcedureDTO> listPendingSurveys(String actorId, String actorRole) {
        authorizePatient(actorId, actorRole);
        String patient = actorId.trim();
        List<SurveyProcedureDTO> pending = procedureGateway.listExecutedProcedures(patient, actorRole).stream()
                .filter(p -> withinWindow(p.executedAt()))
                .filter(p -> repository.findByProcedureId(p.procedureId()).isEmpty())
                .sorted(Comparator.comparing(SurveyProcedureDTO::executedAt).reversed()).toList();
        record("PATIENT_SURVEYS_LISTED", patient, "count=" + pending.size());
        return pending;
    }

    @Override public SurveyQuestionnaireDTO getQuestionnaire(String procedureId, String actorId, String actorRole) {
        authorizePatient(actorId, actorRole);
        SurveyProcedureDTO procedure = requireOwnAvailable(procedureId, actorId.trim(), actorRole);
        record("PATIENT_SURVEY_QUESTIONNAIRE_VIEWED", actorId.trim(), "procedure=" + procedure.procedureId());
        return new SurveyQuestionnaireDTO(questions, answerWindowDays);
    }

    @Override public synchronized SurveyResponseDTO submitSurvey(SubmitSurveyDTO request) {
        Objects.requireNonNull(request, "request");
        authorizePatient(request.actorId(), request.actorRole());
        String patient = request.actorId().trim();
        SurveyProcedureDTO procedure = requireOwnAvailable(request.procedureId(), patient, request.actorRole());
        List<String> invalid = rules.invalidFields(request, questions);
        if (!invalid.isEmpty()) {
            auditBestEffort("PATIENT_SURVEY_REJECTED", patient, "invalid=" + invalid);
            throw new InvalidSurveyAnswersException("Required or valid answers are missing.", invalid);
        }
        Instant now = clock.instant();
        Survey response = new Survey("SUR-" + UUID.randomUUID(), patient, procedure.procedureId(),
                request.ratings(), request.comment() == null || request.comment().isBlank() ? null : request.comment().trim(), now);
        // Record access/change before persistence: an audit outage must not silently commit untraceable clinical data.
        record("PATIENT_SURVEY_SUBMITTED", patient, "procedure=" + procedure.procedureId());
        try {
            return repository.save(response).toDTO();
        } catch (IllegalStateException duplicate) {
            auditBestEffort("PATIENT_SURVEY_DUPLICATE_REJECTED", patient, "procedure=" + procedure.procedureId());
            throw new SurveyAlreadySubmittedException("This procedure's survey has already been submitted.");
        } catch (RuntimeException failure) {
            auditBestEffort("PATIENT_SURVEY_SUBMISSION_FAILED", patient, "procedure=" + procedure.procedureId());
            throw failure;
        }
    }

    @Override public SurveyAggregateDTO getAggregatedResults(String actorId, String actorRole) {
        if (blank(actorId) || !(access.canGenerateOperationalReports(actorId, actorRole)
                || access.canViewUsageStatistics(actorId, actorRole))) {
            auditBestEffort("PATIENT_SURVEY_AGGREGATION_ACCESS_DENIED", actorId, "role=" + actorRole);
            throw new SurveyAccessDeniedException("Role is not allowed to view aggregated survey results.");
        }
        List<Survey> all = repository.findAll();
        Map<String, SurveyAggregateDTO.QuestionAggregateDTO> aggregates = new LinkedHashMap<>();
        for (SurveyQuestionDTO question : questions) {
            long count = 0;
            long sum = 0;
            for (Survey response : all) {
                Integer rating = response.getRatings().get(question.questionId());
                if (rating != null) { count++; sum += rating; }
            }
            aggregates.put(question.questionId(), new SurveyAggregateDTO.QuestionAggregateDTO(count,
                    count == 0 ? 0.0 : (double) sum / count));
        }
        record("PATIENT_SURVEY_AGGREGATES_VIEWED", actorId.trim(), "responseCount=" + all.size());
        return new SurveyAggregateDTO(all.size(), aggregates,
                all.stream().filter(s -> s.getComment() != null && !s.getComment().isBlank()).count());
    }

    private SurveyProcedureDTO requireOwnAvailable(String procedureId, String patient, String role) {
        if (blank(procedureId) || !procedureGateway.isOwnExecutedProcedure(patient, procedureId.trim(), role)) {
            auditBestEffort("PATIENT_SURVEY_NOT_AVAILABLE", patient, "procedure=" + procedureId);
            throw new SurveyNotAvailableException("Survey is not available for this procedure.");
        }
        SurveyProcedureDTO procedure = procedureGateway.listExecutedProcedures(patient, role).stream()
                .filter(p -> p.procedureId().equals(procedureId.trim())).findFirst().orElseThrow(() -> {
                    auditBestEffort("PATIENT_SURVEY_NOT_AVAILABLE", patient, "procedure=" + procedureId);
                    return new SurveyNotAvailableException("Survey is not available for this procedure.");
                });
        if (repository.findByProcedureId(procedure.procedureId()).isPresent()) {
            auditBestEffort("PATIENT_SURVEY_DUPLICATE_REJECTED", patient, "procedure=" + procedure.procedureId());
            throw new SurveyAlreadySubmittedException("This procedure's survey has already been submitted.");
        }
        if (!withinWindow(procedure.executedAt())) {
            auditBestEffort("PATIENT_SURVEY_WINDOW_EXPIRED", patient, "procedure=" + procedure.procedureId());
            throw new SurveyNotAvailableException("The answer window for this survey has expired.");
        }
        return procedure;
    }

    private boolean withinWindow(Instant executedAt) {
        Instant now = clock.instant();
        return executedAt != null && !executedAt.isAfter(now)
                && !executedAt.isBefore(now.minus(Duration.ofDays(answerWindowDays)));
    }
    private void authorizePatient(String actorId, String role) {
        if (blank(actorId) || !access.canManageOwnAppointments(actorId, role)) {
            auditBestEffort("PATIENT_SURVEY_ACCESS_DENIED", actorId, "role=" + role);
            throw new SurveyAccessDeniedException("Only a patient may access their own surveys.");
        }
    }
    private void record(String action, String actor, String detail) {
        audit.recordEvent(new AuditEventDTO(action, actor, "patient-satisfaction-surveys", null, null, detail, clock.instant()));
    }
    private void auditBestEffort(String action, String actor, String detail) {
        try { record(action, blank(actor) ? "UNKNOWN" : actor.trim(), detail); } catch (RuntimeException ignored) { }
    }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
}
