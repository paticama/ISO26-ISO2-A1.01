package com.sescam.radiodiagnostics.communication.service;

import com.sescam.radiodiagnostics.common.communication.*;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.internal.SurveyRules;
import com.sescam.radiodiagnostics.communication.repository.InMemorySurveyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SurveyServiceImplTest {
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private InMemorySurveyRepository repository;
    private ExecutedProcedureSurveyGateway procedures;
    private AccessControlService access;
    private AuditService audit;
    private SurveyServiceImpl service;
    private final List<SurveyQuestionDTO> questions = List.of(new SurveyQuestionDTO("care", "Care?", true, 1, 5));

    @BeforeEach void setUp() {
        repository = new InMemorySurveyRepository();
        procedures = mock(ExecutedProcedureSurveyGateway.class);
        access = mock(AccessControlService.class);
        audit = mock(AuditService.class);
        when(access.canManageOwnAppointments("PAT-1", "PATIENT")).thenReturn(true);
        when(procedures.listExecutedProcedures("PAT-1", "PATIENT")).thenReturn(List.of(
                new SurveyProcedureDTO("EXE-1", NOW.minusSeconds(86400)),
                new SurveyProcedureDTO("EXE-OLD", NOW.minusSeconds(31L * 86400))));
        when(procedures.isOwnExecutedProcedure("PAT-1", "EXE-1", "PATIENT")).thenReturn(true);
        when(procedures.isOwnExecutedProcedure("PAT-1", "EXE-OLD", "PATIENT")).thenReturn(true);
        service = new SurveyServiceImpl(repository, procedures, access, audit, questions, 30,
                new SurveyRules(), Clock.fixed(NOW, ZoneOffset.UTC));
    }
    @Test void pendingIncludesOnlyOwnExecutedWithinWindowAndNotAnswered() {
        assertEquals(List.of("EXE-1"), service.listPendingSurveys("PAT-1", "PATIENT").stream()
                .map(SurveyProcedureDTO::procedureId).toList());
        verify(audit).recordEvent(argThat(e -> e.action().equals("PATIENT_SURVEYS_LISTED")));
    }
    @Test void noPendingSurveysReturnsEmptyList() {
        when(procedures.listExecutedProcedures("PAT-1", "PATIENT")).thenReturn(List.of());
        assertTrue(service.listPendingSurveys("PAT-1", "PATIENT").isEmpty());
    }
    @Test void auditIsWrittenBeforeClinicalProcedureRead() {
        service.listPendingSurveys("PAT-1", "PATIENT");
        InOrder order = inOrder(audit, procedures);
        order.verify(audit).recordEvent(argThat(e -> e.action().equals("PATIENT_SURVEYS_LISTED")));
        order.verify(procedures).listExecutedProcedures("PAT-1", "PATIENT");
    }
    @Test void questionnaireRequiresPatientOwnAvailableProcedure() {
        assertEquals(questions, service.getQuestionnaire("EXE-1", "PAT-1", "PATIENT").questions());
        assertThrows(SurveyNotAvailableException.class, () -> service.getQuestionnaire("OTHER", "PAT-1", "PATIENT"));
        verify(procedures, never()).isOwnExecutedProcedure(anyString(), anyString(), anyString());
        verify(procedures, times(2)).listExecutedProcedures("PAT-1", "PATIENT");
    }
    @Test void requiredAndOutOfRangeRatingsRejected() {
        assertThrows(InvalidSurveyAnswersException.class, () -> service.submitSurvey(
                new SubmitSurveyDTO("EXE-1", Map.of(), null, "PAT-1", "PATIENT")));
        assertThrows(InvalidSurveyAnswersException.class, () -> service.submitSurvey(
                new SubmitSurveyDTO("EXE-1", Map.of("care", 6), null, "PAT-1", "PATIENT")));
    }
    @Test void submissionIsStoredExactlyOnceAndDuplicateRejected() {
        SubmitSurveyDTO request = new SubmitSurveyDTO("EXE-1", Map.of("care", 5), "Thanks", "PAT-1", "PATIENT");
        assertEquals("EXE-1", service.submitSurvey(request).procedureId());
        assertThrows(SurveyAlreadySubmittedException.class, () -> service.submitSurvey(request));
        assertEquals(1, repository.findAll().size());
    }
    @Test void failedSubmissionAuditDoesNotPersistSurvey() {
        doThrow(new IllegalStateException("audit unavailable")).when(audit)
                .recordEvent(argThat(e -> e.action().equals("PATIENT_SURVEY_SUBMITTED")));
        assertThrows(IllegalStateException.class, () -> service.submitSurvey(
                new SubmitSurveyDTO("EXE-1", Map.of("care", 4), null, "PAT-1", "PATIENT")));
        assertTrue(repository.findAll().isEmpty());
    }
    @Test void expiredAndNonOwnedProcedureAreUnavailable() {
        assertThrows(SurveyNotAvailableException.class, () -> service.submitSurvey(
                new SubmitSurveyDTO("EXE-OLD", Map.of("care", 4), null, "PAT-1", "PATIENT")));
        assertThrows(SurveyNotAvailableException.class, () -> service.submitSurvey(
                new SubmitSurveyDTO("OTHER", Map.of("care", 4), null, "PAT-1", "PATIENT")));
    }
    @Test void aggregatesHaveNoPatientOrProcedureIdentifiers() {
        when(access.canGenerateOperationalReports("ADM-1", "ADMISSIONS_STAFF")).thenReturn(true);
        service.submitSurvey(new SubmitSurveyDTO("EXE-1", Map.of("care", 4), "Comment", "PAT-1", "PATIENT"));
        SurveyAggregateDTO result = service.getAggregatedResults("ADM-1", "ADMISSIONS_STAFF");
        assertEquals(1, result.responseCount());
        assertEquals(4.0, result.questions().get("care").averageRating());
        assertEquals(1, result.commentsCount());
        assertFalse(result.toString().contains("PAT-1"));
        assertFalse(result.toString().contains("EXE-1"));
    }
    @Test void roleCheckAndMandatoryAuditFailuresPreventClinicalDataRead() {
        when(access.canManageOwnAppointments("PAT-1", "PHYSICIAN")).thenReturn(false);
        assertThrows(SurveyAccessDeniedException.class, () -> service.listPendingSurveys("PAT-1", "PHYSICIAN"));
        doThrow(new IllegalStateException("audit unavailable")).when(audit).recordEvent(argThat(e -> e.action().equals("PATIENT_SURVEYS_LISTED")));
        assertThrows(IllegalStateException.class, () -> service.listPendingSurveys("PAT-1", "PATIENT"));
        verify(procedures, never()).listExecutedProcedures("PAT-1", "PATIENT");
    }
    @Test void rejectsMalformedQuestionnaireAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new SurveyServiceImpl(repository, procedures, access, audit,
                List.of(new SurveyQuestionDTO("q", "", true, 1, 5)), 30, new SurveyRules(), Clock.fixed(NOW, ZoneOffset.UTC)));
        assertThrows(IllegalArgumentException.class, () -> new SurveyServiceImpl(repository, procedures, access, audit,
                List.of(questions.get(0), questions.get(0)), 30, new SurveyRules(), Clock.fixed(NOW, ZoneOffset.UTC)));
        assertThrows(IllegalArgumentException.class, () -> new SurveyServiceImpl(repository, procedures, access, audit,
                questions, 0, new SurveyRules(), Clock.fixed(NOW, ZoneOffset.UTC)));
    }
    @Test void unauthorizedAnalyticsRoleRejected() {
        when(access.canGenerateOperationalReports("X", "PATIENT")).thenReturn(false);
        when(access.canViewUsageStatistics("X", "PATIENT")).thenReturn(false);
        assertThrows(SurveyAccessDeniedException.class, () -> service.getAggregatedResults("X", "PATIENT"));
    }
}
