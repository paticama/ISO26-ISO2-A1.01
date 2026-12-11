package com.sescam.radiodiagnostics.orders.service;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeNotFoundException;
import com.sescam.radiodiagnostics.common.orders.ConstraintType;
import com.sescam.radiodiagnostics.common.orders.FollowUpQueuedEvent;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.IneligibleSurveillanceExamException;
import com.sescam.radiodiagnostics.common.orders.InvalidOrderDataException;
import com.sescam.radiodiagnostics.common.orders.PatientSafetyGateway;
import com.sescam.radiodiagnostics.common.orders.PeriodicOrderDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.orders.SafetyAlertException;
import com.sescam.radiodiagnostics.common.orders.SafetyConstraintDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillanceEventPublisher;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanNotFoundException;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedOrderAccessException;
import com.sescam.radiodiagnostics.common.orders.UpcomingFollowUpDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.internal.InMemoryExamTypeService;
import com.sescam.radiodiagnostics.orders.internal.RecurrenceCalculator;
import com.sescam.radiodiagnostics.orders.internal.SafetyRules;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SurveillanceServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-02T09:00:00Z");
    private static final String DOCTOR = "dr-1";
    private static final SafetyConstraintDTO ALLERGY =
            new SafetyConstraintDTO("c-1", ConstraintType.CONTRAST_ALLERGY, false, "Iodine allergy");

    private final AccessControlService accessControl = AccessControlService.standardRolesOnly();
    private SurveillancePlanRepository repository;
    private PatientSafetyGateway safetyGateway;
    private AuditService auditService;
    private SurveillanceEventPublisher eventPublisher;
    private SurveillanceServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = spy(new InMemorySurveillancePlanRepository());
        safetyGateway = mock(PatientSafetyGateway.class);
        when(safetyGateway.getActiveConstraints(any())).thenReturn(List.of());
        auditService = mock(AuditService.class);
        eventPublisher = mock(SurveillanceEventPublisher.class);
        service = new SurveillanceServiceImpl(repository, new InMemoryExamTypeService(), safetyGateway,
                accessControl, auditService, eventPublisher, new SafetyRules(), new RecurrenceCalculator(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static PeriodicOrderDTO request(String exam, RecurrenceInterval interval, int occurrences,
                                            String override, List<String> acknowledged, String role) {
        return new PeriodicOrderDTO("PAT-1", exam, "Pulmonary nodule surveillance", "6 mm nodule in right lobe",
                "Fleischner follow-up", PriorityLevel.ROUTINE, interval, occurrences, "REP-9", "ORD-1", override,
                acknowledged, DOCTOR, role);
    }

    private static PeriodicOrderDTO request(String exam, RecurrenceInterval interval, int occurrences) {
        return request(exam, interval, occurrences, null, List.of(), "PHYSICIAN");
    }

    private List<String> auditActions() {
        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService, atLeastOnce()).recordEvent(captor.capture());
        return captor.getAllValues().stream().map(AuditEventDTO::action).toList();
    }

    @Test
    @DisplayName("AC2 / main flow: plan stored, due dates computed and one follow-up queued per date")
    void createsPlanAndQueuesFollowUps() {
        SurveillancePlanDTO plan = service.createSurveillancePlan(request("xr-chest", RecurrenceInterval.SIX_MONTHS, 3));

        assertThat(plan.planNumber()).startsWith("SVP-2026-");
        assertThat(plan.examTypeCode()).isEqualTo("XR-CHEST");
        assertThat(plan.startDate()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(plan.followUps()).extracting(f -> f.dueDate()).containsExactly(
                LocalDate.of(2027, 6, 2), LocalDate.of(2027, 12, 2), LocalDate.of(2028, 6, 2));
        assertThat(plan.followUps()).allMatch(f -> f.status() == FollowUpStatus.QUEUED);
        assertThat(plan.followUps()).extracting(f -> f.sequence()).containsExactly(1, 2, 3);
        assertThat(plan.sourceReportId()).isEqualTo("REP-9");
        assertThat(plan.baselineOrderId()).isEqualTo("ORD-1");
        assertThat(plan.orderedBy()).isEqualTo(DOCTOR);
        assertThat(plan.version()).isEqualTo(1L);
        assertThat(plan.consent()).isNull();
        assertThat(plan.overrideApproved()).isFalse();
        assertThat(repository.findById(plan.planId())).isPresent();

        ArgumentCaptor<FollowUpQueuedEvent> events = ArgumentCaptor.forClass(FollowUpQueuedEvent.class);
        verify(eventPublisher, times(3)).publishFollowUpQueued(events.capture());
        assertThat(events.getAllValues()).extracting(FollowUpQueuedEvent::dueDate)
                .containsExactly(LocalDate.of(2027, 6, 2), LocalDate.of(2027, 12, 2), LocalDate.of(2028, 6, 2));
        assertThat(events.getAllValues()).allMatch(e -> e.planId().equals(plan.planId())
                && e.patientId().equals("PAT-1") && e.priority() == PriorityLevel.ROUTINE);
        assertThat(auditActions()).containsExactly("SURVEILLANCE_PLAN_CREATED");
    }

    @Test
    @DisplayName("Contrast examination attaches consent and preparation")
    void contrastAttachesConsent() {
        SurveillancePlanDTO plan = service.createSurveillancePlan(request("CT-ABD-C", RecurrenceInterval.TWELVE_MONTHS, 2));

        assertThat(plan.requiresContrast()).isTrue();
        assertThat(plan.consent()).isNotNull();
        assertThat(plan.consent().consentTemplateId()).isEqualTo("CONSENT-CONTRAST");
    }

    @Test
    @DisplayName("Step 2: only eligible examination types are listed")
    void listsEligibleTypes() {
        List<ExamTypeDTO> types = service.listEligibleExamTypes(DOCTOR, "PHYSICIAN");

        assertThat(types).extracting(ExamTypeDTO::code)
                .containsExactlyInAnyOrder("XR-CHEST", "CT-ABD-C", "MR-BRAIN", "US-ABD")
                .doesNotContain("MR-KNEE-C", "XR-OLD");
    }

    @Test
    @DisplayName("AC1 / 3a: an ineligible examination type cannot be configured for recurrence")
    void rejectsIneligibleExam() {
        assertThatThrownBy(() -> service.createSurveillancePlan(request("MR-KNEE-C", RecurrenceInterval.SIX_MONTHS, 2)))
                .isInstanceOf(IneligibleSurveillanceExamException.class)
                .satisfies(ex -> assertThat(((IneligibleSurveillanceExamException) ex).getExamTypeCode())
                        .isEqualTo("MR-KNEE-C"));

        verify(repository, never()).save(any());
        verifyNoInteractions(eventPublisher, safetyGateway);
        assertThat(auditActions()).containsExactly("SURVEILLANCE_PLAN_INELIGIBLE_EXAM");
    }

    @Test
    @DisplayName("Unknown or inactive examination type is reported as not found")
    void unknownExam() {
        assertThatThrownBy(() -> service.createSurveillancePlan(request("XR-OLD", RecurrenceInterval.SIX_MONTHS, 1)))
                .isInstanceOf(ExamTypeNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("Missing data and recurrence out of range are rejected with the invalid fields")
    void rejectsInvalidData() {
        PeriodicOrderDTO empty = new PeriodicOrderDTO(" ", null, "", null, " ", null, null, 0, null, null, null,
                null, DOCTOR, "PHYSICIAN");
        assertThatThrownBy(() -> service.createSurveillancePlan(empty))
                .isInstanceOf(InvalidOrderDataException.class)
                .satisfies(ex -> assertThat(((InvalidOrderDataException) ex).getInvalidFields()).containsExactly(
                        "patientId", "examTypeCode", "surveillanceProtocol", "clinicalIndication",
                        "clinicalJustification", "priority", "recurrenceInterval"));

        assertThatThrownBy(() -> service.createSurveillancePlan(request("XR-CHEST", RecurrenceInterval.SIX_MONTHS, 5)))
                .isInstanceOf(InvalidOrderDataException.class)
                .satisfies(ex -> assertThat(((InvalidOrderDataException) ex).getInvalidFields())
                        .containsExactly("occurrences"));
        assertThatThrownBy(() -> service.createSurveillancePlan(request("XR-CHEST", RecurrenceInterval.SIX_MONTHS, 0)))
                .isInstanceOf(InvalidOrderDataException.class);
        verify(repository, never()).save(any());
        assertThat(auditActions()).containsOnly("SURVEILLANCE_PLAN_REJECTED");
    }

    @Test
    @DisplayName("Only physicians may prescribe; an unidentified actor is refused too")
    void refusesOtherRoles() {
        assertThatThrownBy(() -> service.createSurveillancePlan(
                request("XR-CHEST", RecurrenceInterval.SIX_MONTHS, 1, null, List.of(), "ADMISSIONS_STAFF")))
                .isInstanceOf(UnauthorizedOrderAccessException.class);
        PeriodicOrderDTO anonymous = new PeriodicOrderDTO("PAT-1", "XR-CHEST", "p", "i", "j", PriorityLevel.ROUTINE,
                RecurrenceInterval.SIX_MONTHS, 1, null, null, null, List.of(), " ", "PHYSICIAN");
        assertThatThrownBy(() -> service.createSurveillancePlan(anonymous))
                .isInstanceOf(UnauthorizedOrderAccessException.class);
        assertThatThrownBy(() -> service.listEligibleExamTypes(DOCTOR, "PATIENT"))
                .isInstanceOf(UnauthorizedOrderAccessException.class);
        verify(repository, never()).save(any());
        assertThat(auditActions()).containsOnly("SURVEILLANCE_ACCESS_DENIED");
    }

    @Test
    @DisplayName("Include (safety): incompatible constraint without override raises an alert and stores nothing")
    void safetyAlert() {
        when(safetyGateway.getActiveConstraints("PAT-1")).thenReturn(List.of(ALLERGY));

        assertThatThrownBy(() -> service.createSurveillancePlan(request("CT-ABD-C", RecurrenceInterval.SIX_MONTHS, 2)))
                .isInstanceOf(SafetyAlertException.class)
                .satisfies(ex -> assertThat(((SafetyAlertException) ex).getConstraints()).containsExactly(ALLERGY));
        verify(repository, never()).save(any());
        verifyNoInteractions(eventPublisher);
        assertThat(auditActions()).containsExactly("SURVEILLANCE_PLAN_SAFETY_ALERT");
    }

    @Test
    @DisplayName("Include (safety): justification without acknowledging every constraint is still refused")
    void overrideNeedsAcknowledgement() {
        when(safetyGateway.getActiveConstraints("PAT-1")).thenReturn(List.of(ALLERGY));

        assertThatThrownBy(() -> service.createSurveillancePlan(
                request("CT-ABD-C", RecurrenceInterval.SIX_MONTHS, 2, "Benefit outweighs risk", List.of(), "PHYSICIAN")))
                .isInstanceOf(SafetyAlertException.class);
    }

    @Test
    @DisplayName("Include (safety): acknowledged constraint with justification is stored as an audited override")
    void safetyOverride() {
        when(safetyGateway.getActiveConstraints("PAT-1")).thenReturn(List.of(ALLERGY));

        SurveillancePlanDTO plan = service.createSurveillancePlan(request("CT-ABD-C", RecurrenceInterval.SIX_MONTHS, 2,
                "Premedication protocol", List.of("c-1"), "PHYSICIAN"));

        assertThat(plan.overrideApproved()).isTrue();
        assertThat(plan.overrideJustification()).isEqualTo("Premedication protocol");
        assertThat(auditActions()).containsExactly("SURVEILLANCE_PLAN_OVERRIDE_APPROVED");
        verify(eventPublisher, times(2)).publishFollowUpQueued(any());
    }

    @Test
    @DisplayName("Constraints that do not affect the examination do not block it")
    void compatibleConstraintIgnored() {
        when(safetyGateway.getActiveConstraints("PAT-1")).thenReturn(List.of(ALLERGY));

        SurveillancePlanDTO plan = service.createSurveillancePlan(request("XR-CHEST", RecurrenceInterval.THREE_MONTHS, 8));

        assertThat(plan.followUps()).hasSize(8);
        assertThat(plan.followUps().get(7).dueDate()).isEqualTo(LocalDate.of(2028, 12, 2));
    }

    @Test
    @DisplayName("NFR-11: if the audit store fails before saving, nothing is stored or queued")
    void auditFailureStoresNothing() {
        doThrow(new IllegalStateException("audit down")).when(auditService).recordEvent(any());

        assertThatThrownBy(() -> service.createSurveillancePlan(request("XR-CHEST", RecurrenceInterval.SIX_MONTHS, 1)))
                .isInstanceOf(IllegalStateException.class);
        verify(repository, never()).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("If saving fails after the audit, a compensating entry is recorded and nothing is queued")
    void saveFailureIsAudited() {
        SurveillancePlanRepository failing = mock(SurveillancePlanRepository.class);
        when(failing.save(any())).thenThrow(new IllegalStateException("db down"));
        service = new SurveillanceServiceImpl(failing, new InMemoryExamTypeService(), safetyGateway, accessControl,
                auditService, eventPublisher);

        assertThatThrownBy(() -> service.createSurveillancePlan(request("XR-CHEST", RecurrenceInterval.SIX_MONTHS, 1)))
                .hasMessage("db down");
        assertThat(auditActions()).containsExactly("SURVEILLANCE_PLAN_CREATED", "SURVEILLANCE_PLAN_CREATION_FAILED");
        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("A refusal is still reported when the audit store is down")
    void refusalSurvivesAuditFailure() {
        doThrow(new IllegalStateException("audit down")).when(auditService).recordEvent(any());

        assertThatThrownBy(() -> service.createSurveillancePlan(request("MR-KNEE-C", RecurrenceInterval.SIX_MONTHS, 1)))
                .isInstanceOf(IneligibleSurveillanceExamException.class);
    }

    @Test
    @DisplayName("Step 8: the physician consults their plan; another physician's plan is not found")
    void getPlan() {
        SurveillancePlanDTO created = service.createSurveillancePlan(request("US-ABD", RecurrenceInterval.TWELVE_MONTHS, 1));

        assertThat(service.getSurveillancePlan(created.planId(), DOCTOR, "PHYSICIAN")).isEqualTo(created);
        assertThatThrownBy(() -> service.getSurveillancePlan(created.planId(), "dr-2", "PHYSICIAN"))
                .isInstanceOf(SurveillancePlanNotFoundException.class);
        assertThatThrownBy(() -> service.getSurveillancePlan("SVP-NONE", DOCTOR, "PHYSICIAN"))
                .isInstanceOf(SurveillancePlanNotFoundException.class);
        assertThat(auditActions()).contains("SURVEILLANCE_PLAN_VIEWED", "SURVEILLANCE_PLAN_NOT_FOUND");
    }

    @Test
    @DisplayName("Reminder: only the actor's queued follow-ups inside the window, earliest first")
    void upcomingFollowUps() {
        Instant created = Instant.parse("2026-09-15T08:00:00Z");
        repository.save(planCreatedAt(created, DOCTOR, LocalDate.of(2026, 12, 15), LocalDate.of(2027, 3, 15)));
        repository.save(planCreatedAt(created.plusSeconds(1), DOCTOR, LocalDate.of(2026, 12, 5)));
        repository.save(planCreatedAt(created, "dr-2", LocalDate.of(2026, 12, 3)));

        List<UpcomingFollowUpDTO> upcoming = service.listUpcomingFollowUps(30, DOCTOR, "PHYSICIAN");

        assertThat(upcoming).extracting(UpcomingFollowUpDTO::dueDate)
                .containsExactly(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 15));
        assertThat(service.listUpcomingFollowUps(0, DOCTOR, "PHYSICIAN")).isEmpty();
        assertThat(auditActions()).contains("SURVEILLANCE_FOLLOW_UPS_VIEWED");
    }

    @Test
    @DisplayName("Reminder window must be between 0 and 365 days")
    void upcomingWindowValidated() {
        assertThatThrownBy(() -> service.listUpcomingFollowUps(-1, DOCTOR, "PHYSICIAN"))
                .isInstanceOf(InvalidOrderDataException.class);
        assertThatThrownBy(() -> service.listUpcomingFollowUps(366, DOCTOR, "PHYSICIAN"))
                .isInstanceOf(InvalidOrderDataException.class);
    }

    @Test
    @DisplayName("Constructor rejects missing collaborators and requests")
    void nullChecks() {
        assertThatNullPointerException().isThrownBy(() -> new SurveillanceServiceImpl(null,
                new InMemoryExamTypeService(), safetyGateway, accessControl, auditService, eventPublisher));
        assertThatNullPointerException().isThrownBy(() -> service.createSurveillancePlan(null));
    }

    private static SurveillancePlan planCreatedAt(Instant createdAt, String doctor, LocalDate... dueDates) {
        List<com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence> followUps = new java.util.ArrayList<>();
        for (int i = 0; i < dueDates.length; i++) {
            followUps.add(new com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence(i + 1, dueDates[i]));
        }
        return new SurveillancePlan("SVP-" + doctor + createdAt.getEpochSecond(), "SVP-2026-" + createdAt.getEpochSecond(),
                new SurveillancePlan.Details("PAT-1", "XR-CHEST", "Chest X-ray", null, "Nodule", "i", "j",
                        PriorityLevel.ROUTINE, RecurrenceInterval.THREE_MONTHS, false, null, null, null, null),
                doctor, createdAt, LocalDate.of(2026, 9, 15), followUps);
    }
}
