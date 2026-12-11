package com.sescam.radiodiagnostics.communication.service;

import com.sescam.radiodiagnostics.common.communication.IncidentFormDataDTO;
import com.sescam.radiodiagnostics.common.communication.InvalidIncidentDataException;
import com.sescam.radiodiagnostics.common.communication.LinkedItemNotOwnedException;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentEventPublisher;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentReportedEvent;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentStatus;
import com.sescam.radiodiagnostics.common.communication.SubmitIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.UnauthorizedIncidentAccessException;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.domain.PatientIncident;
import com.sescam.radiodiagnostics.communication.internal.IncidentRules;
import com.sescam.radiodiagnostics.communication.internal.InMemoryPatientCareItemGateway;
import com.sescam.radiodiagnostics.communication.repository.InMemoryPatientIncidentRepository;
import com.sescam.radiodiagnostics.communication.repository.PatientIncidentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Iterator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PatientIncidentServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private PatientIncidentRepository repository;
    private PatientIncidentEventPublisher publisher;
    private AuditService audit;
    private PatientIncidentServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryPatientIncidentRepository();
        publisher = mock(PatientIncidentEventPublisher.class);
        audit = mock(AuditService.class);
        service = build(repository);
    }

    private static AccessControlService access() {
        return AccessControlService.standardRolesOnly();
    }

    private PatientIncidentServiceImpl build(PatientIncidentRepository repo) {
        return new PatientIncidentServiceImpl(repo, new InMemoryPatientCareItemGateway(), publisher,
                access(), audit, new IncidentRules(), CLOCK);
    }

    private static SubmitIncidentDTO req(String actor, String role, PatientIncidentCategory cat, LocalDate on,
                                         String desc, LinkedItemType type, String id, boolean ack) {
        return new SubmitIncidentDTO(cat, on, desc, type, id, ack, actor, role);
    }

    private static SubmitIncidentDTO simple() {
        return req("PAT-DEMO-1", "PATIENT", PatientIncidentCategory.WAITING_TIME, TODAY, "  Waited 2 hours  ",
                null, null, false);
    }

    private List<String> auditActions() {
        ArgumentCaptor<AuditEventDTO> c = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(audit, atLeastOnce()).recordEvent(c.capture());
        return c.getAllValues().stream().map(AuditEventDTO::action).toList();
    }

    @Test
    void mainFlow() {
        PatientIncidentDTO dto = service.submitIncident(simple());

        assertThat(dto.status()).isEqualTo(PatientIncidentStatus.RECEIVED);
        assertThat(dto.patientId()).isEqualTo("PAT-DEMO-1");
        assertThat(dto.incidentId()).matches("PIN-[0-9A-F]{8}");
        assertThat(dto.trackingNumber()).matches("INC-2026-[0-9A-F]{8}");
        assertThat(dto.description()).isEqualTo("Waited 2 hours");
        assertThat(dto.linkedItemType()).isNull();
        assertThat(dto.linkedItemId()).isNull();
        assertThat(dto.staffResponse()).isNull();
        assertThat(dto.submittedAt()).isEqualTo(NOW);
        assertThat(repository.count()).isEqualTo(1);
        assertThat(auditActions()).containsExactly("PATIENT_INCIDENT_SUBMITTED");
        ArgumentCaptor<AuditEventDTO> c = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(audit).recordEvent(c.capture());
        assertThat(c.getValue().actorId()).isEqualTo("PAT-DEMO-1");
        assertThat(c.getValue().resourceKey()).isEqualTo(dto.incidentId());
        ArgumentCaptor<PatientIncidentReportedEvent> e = ArgumentCaptor.forClass(PatientIncidentReportedEvent.class);
        verify(publisher).publishIncidentReported(e.capture());
        assertThat(e.getValue().incidentId()).isEqualTo(dto.incidentId());
        assertThat(e.getValue().trackingNumber()).isEqualTo(dto.trackingNumber());
    }

    @Test
    void actorIdIsTrimmed() {
        PatientIncidentDTO dto = service.submitIncident(req(" PAT-DEMO-1 ", "PATIENT",
                PatientIncidentCategory.FACILITIES, TODAY, "x", null, null, false));
        assertThat(dto.patientId()).isEqualTo("PAT-DEMO-1");
    }

    @Test
    void linkedOwnItemAccepted() {
        PatientIncidentDTO dto = service.submitIncident(req("PAT-DEMO-1", "PATIENT",
                PatientIncidentCategory.CARE_RECEIVED, TODAY, "x", LinkedItemType.PROCEDURE, " EXE-DEMO-XR ", false));
        assertThat(dto.linkedItemType()).isEqualTo(LinkedItemType.PROCEDURE);
        assertThat(dto.linkedItemId()).isEqualTo("EXE-DEMO-XR");
    }

    @Test
    void clinicalConcernAcknowledgedAccepted() {
        assertThat(service.submitIncident(req("PAT-DEMO-1", "PATIENT", PatientIncidentCategory.CLINICAL_CONCERN,
                TODAY, "x", null, null, true)).category()).isEqualTo(PatientIncidentCategory.CLINICAL_CONCERN);
    }

    @Test
    void a1InvalidDataRejectedAndAudited() {
        SubmitIncidentDTO bad = req("PAT-DEMO-1", "PATIENT", PatientIncidentCategory.FACILITIES, TODAY, " ",
                null, null, false);
        assertThatThrownBy(() -> service.submitIncident(bad))
                .isInstanceOfSatisfying(InvalidIncidentDataException.class,
                        ex -> assertThat(ex.getInvalidFields()).containsExactly("description"));
        assertThat(repository.count()).isZero();
        assertThat(auditActions()).containsExactly("PATIENT_INCIDENT_REJECTED");
        verifyNoInteractions(publisher);
    }

    @Test
    void a2ClinicalConcernWithoutAcknowledgementRejected() {
        SubmitIncidentDTO bad = req("PAT-DEMO-1", "PATIENT", PatientIncidentCategory.CLINICAL_CONCERN, TODAY, "x",
                null, null, false);
        assertThatThrownBy(() -> service.submitIncident(bad))
                .isInstanceOfSatisfying(InvalidIncidentDataException.class,
                        ex -> assertThat(ex.getInvalidFields()).containsExactly("emergencyNoticeAcknowledged"));
        assertThat(repository.count()).isZero();
        assertThat(auditActions()).containsExactly("PATIENT_INCIDENT_REJECTED");
    }

    @Test
    void a3OtherPatientsItemRejected() {
        SubmitIncidentDTO bad = req("PAT-DEMO-1", "PATIENT", PatientIncidentCategory.FACILITIES, TODAY, "x",
                LinkedItemType.APPOINTMENT, "BKG-DEMO-2", false);
        assertThatThrownBy(() -> service.submitIncident(bad)).isInstanceOf(LinkedItemNotOwnedException.class);
        assertThat(repository.count()).isZero();
        assertThat(auditActions()).containsExactly("PATIENT_INCIDENT_LINK_REJECTED");
        verifyNoInteractions(publisher);
    }

    @Test
    void a3UnknownItemRejected() {
        SubmitIncidentDTO bad = req("PAT-DEMO-1", "PATIENT", PatientIncidentCategory.FACILITIES, TODAY, "x",
                LinkedItemType.APPOINTMENT, "NOPE", false);
        assertThatThrownBy(() -> service.submitIncident(bad)).isInstanceOf(LinkedItemNotOwnedException.class);
        assertThat(repository.count()).isZero();
    }

    @Test
    void nonPatientAndBlankActorRefusedOnAllMethods() {
        for (String[] actor : new String[][] {{"dr-1", "PHYSICIAN"}, {" ", "PATIENT"}, {null, "PATIENT"}}) {
            assertThatThrownBy(() -> service.getIncidentFormData(actor[0], actor[1]))
                    .isInstanceOf(UnauthorizedIncidentAccessException.class);
            assertThatThrownBy(() -> service.listMyIncidents(actor[0], actor[1]))
                    .isInstanceOf(UnauthorizedIncidentAccessException.class);
            assertThatThrownBy(() -> service.submitIncident(req(actor[0], actor[1],
                    PatientIncidentCategory.FACILITIES, TODAY, "x", null, null, false)))
                    .isInstanceOf(UnauthorizedIncidentAccessException.class);
        }
        assertThat(repository.count()).isZero();
        assertThat(auditActions()).hasSize(9).containsOnly("PATIENT_INCIDENT_ACCESS_DENIED");
        ArgumentCaptor<AuditEventDTO> c = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(audit, atLeastOnce()).recordEvent(c.capture());
        assertThat(c.getAllValues()).anyMatch(a -> a.actorId().equals("UNKNOWN"));
        verifyNoInteractions(publisher);
    }

    @Test
    void refusalAuditFailureStillGivesRefusal() {
        doThrow(new RuntimeException("audit down")).when(audit).recordEvent(any());
        assertThatThrownBy(() -> service.listMyIncidents("dr-1", "PHYSICIAN"))
                .isInstanceOf(UnauthorizedIncidentAccessException.class);
        assertThatThrownBy(() -> service.submitIncident(req("PAT-DEMO-1", "PATIENT",
                PatientIncidentCategory.FACILITIES, TODAY, "", null, null, false)))
                .isInstanceOf(InvalidIncidentDataException.class);
        assertThatThrownBy(() -> service.submitIncident(req("PAT-DEMO-1", "PATIENT",
                PatientIncidentCategory.FACILITIES, TODAY, "x", LinkedItemType.APPOINTMENT, "BKG-DEMO-2", false)))
                .isInstanceOf(LinkedItemNotOwnedException.class);
    }

    @Test
    void nullRequestThrowsNpe() {
        assertThatThrownBy(() -> service.submitIncident(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void formDataHasCategoriesAndOwnItemsAndIsAudited() {
        IncidentFormDataDTO data = service.getIncidentFormData("PAT-DEMO-1", "PATIENT");
        assertThat(data.categories()).containsExactly(PatientIncidentCategory.values());
        assertThat(data.recentItems()).extracting("itemId").containsExactlyInAnyOrder("BKG-DEMO-1", "EXE-DEMO-XR");
        assertThat(auditActions()).containsExactly("PATIENT_INCIDENT_FORM_VIEWED");
    }

    @Test
    void formDataAuditFailureReturnsNothing() {
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());
        assertThatThrownBy(() -> service.getIncidentFormData("PAT-DEMO-1", "PATIENT"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void a4ListsOnlyOwnIncidentsMostRecentFirstAndAudits() {
        Clock[] clocks = {Clock.fixed(NOW, ZoneOffset.UTC), Clock.fixed(NOW.plusSeconds(60), ZoneOffset.UTC)};
        String[] ids = new String[2];
        for (int i = 0; i < 2; i++) {
            ids[i] = new PatientIncidentServiceImpl(repository, new InMemoryPatientCareItemGateway(), publisher,
                    access(), audit, new IncidentRules(), clocks[i])
                    .submitIncident(simple()).incidentId();
        }
        service.submitIncident(req("PAT-DEMO-2", "PATIENT", PatientIncidentCategory.FACILITIES, TODAY, "other",
                null, null, false));

        List<PatientIncidentDTO> mine = service.listMyIncidents("PAT-DEMO-1", "PATIENT");

        assertThat(mine).extracting(PatientIncidentDTO::incidentId).containsExactly(ids[1], ids[0]);
        assertThat(auditActions()).contains("PATIENT_INCIDENTS_VIEWED");
    }

    @Test
    void listAuditFailureReturnsNothing() {
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());
        assertThatThrownBy(() -> service.listMyIncidents("PAT-DEMO-1", "PATIENT"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void submittedAuditFailureStoresAndPublishesNothing() {
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());
        assertThatThrownBy(() -> service.submitIncident(simple())).isInstanceOf(IllegalStateException.class);
        assertThat(repository.count()).isZero();
        verifyNoInteractions(publisher);
    }

    @Test
    void saveFailureCompensatesAndRethrows() {
        PatientIncidentRepository failing = mock(PatientIncidentRepository.class);
        IllegalStateException boom = new IllegalStateException("disk full");
        when(failing.save(any(PatientIncident.class))).thenThrow(boom);
        PatientIncidentServiceImpl svc = build(failing);

        assertThatThrownBy(() -> svc.submitIncident(simple())).isSameAs(boom);

        ArgumentCaptor<AuditEventDTO> c = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(audit, org.mockito.Mockito.times(2)).recordEvent(c.capture());
        assertThat(c.getAllValues()).extracting(AuditEventDTO::action)
                .containsExactly("PATIENT_INCIDENT_SUBMITTED", "PATIENT_INCIDENT_SUBMISSION_FAILED");
        assertThat(c.getAllValues().get(1).resourceKey()).isEqualTo(c.getAllValues().get(0).resourceKey());
        verify(publisher, never()).publishIncidentReported(any());
    }

    @Test
    void constructorNullChecks() {
        var items = new InMemoryPatientCareItemGateway();
        var ac = access();
        var rules = new IncidentRules();
        assertThatThrownBy(() -> new PatientIncidentServiceImpl(null, items, publisher, ac, audit, rules, CLOCK))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PatientIncidentServiceImpl(repository, null, publisher, ac, audit, rules, CLOCK))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PatientIncidentServiceImpl(repository, items, null, ac, audit, rules, CLOCK))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PatientIncidentServiceImpl(repository, items, publisher, null, audit, rules, CLOCK))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PatientIncidentServiceImpl(repository, items, publisher, ac, null, rules, CLOCK))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PatientIncidentServiceImpl(repository, items, publisher, ac, audit, null, CLOCK))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PatientIncidentServiceImpl(repository, items, publisher, ac, audit, rules, null))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void shortConstructorWorks() {
        PatientIncidentServiceImpl svc = new PatientIncidentServiceImpl(repository,
                new InMemoryPatientCareItemGateway(), publisher, access(), audit);
        assertThat(svc.listMyIncidents("PAT-DEMO-1", "PATIENT")).isEmpty();
    }

    @Test
    void publisherFailureStillReturnsStoredIncidentAndAuditsEventFailure() {
        doThrow(new IllegalStateException("queue down")).when(publisher).publishIncidentReported(any());

        PatientIncidentDTO dto = service.submitIncident(simple());

        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.findByPatientId("PAT-DEMO-1")).extracting(PatientIncident::getIncidentId)
                .containsExactly(dto.incidentId());
        ArgumentCaptor<AuditEventDTO> c = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(audit, atLeastOnce()).recordEvent(c.capture());
        AuditEventDTO failed = c.getAllValues().stream()
                .filter(e -> e.action().equals("PATIENT_INCIDENT_EVENT_FAILED")).findFirst().orElseThrow();
        assertThat(failed.actorId()).isEqualTo("PAT-DEMO-1");
        assertThat(failed.resourceKey()).isEqualTo(dto.incidentId());
        assertThat(failed.details()).isEqualTo("Incident stored; reviewing staff not notified: queue down");
    }

    @Test
    void publisherFailureAndAuditFailureStillReturnsIncident() {
        doThrow(new IllegalStateException("queue down")).when(publisher).publishIncidentReported(any());
        doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(
                org.mockito.ArgumentMatchers.argThat(e -> e.action().equals("PATIENT_INCIDENT_EVENT_FAILED")));

        PatientIncidentDTO dto = service.submitIncident(simple());

        assertThat(dto.status()).isEqualTo(PatientIncidentStatus.RECEIVED);
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void trackingNumberIsRegeneratedWhenAlreadyUsed() {
        repository.save(new PatientIncident("PIN-OLD", "INC-2026-T1", "PAT-DEMO-2",
                PatientIncidentCategory.FACILITIES, TODAY, "old", null, null, NOW));
        Iterator<String> ids = List.of("NEW", "T1", "T2").iterator();
        PatientIncidentServiceImpl svc = new PatientIncidentServiceImpl(repository,
                new InMemoryPatientCareItemGateway(), publisher, access(), audit, new IncidentRules(), CLOCK,
                ids::next);

        PatientIncidentDTO dto = svc.submitIncident(simple());

        assertThat(dto.incidentId()).isEqualTo("PIN-NEW");
        assertThat(dto.trackingNumber()).isEqualTo("INC-2026-T2");
        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void failsWhenNoFreeTrackingNumberAfterFiveAttempts() {
        PatientIncidentRepository full = mock(PatientIncidentRepository.class);
        when(full.existsByTrackingNumber(any())).thenReturn(true);
        PatientIncidentServiceImpl svc = new PatientIncidentServiceImpl(full,
                new InMemoryPatientCareItemGateway(), publisher, access(), audit, new IncidentRules(), CLOCK,
                () -> "SAME");

        assertThatThrownBy(() -> svc.submitIncident(simple())).isInstanceOf(IllegalStateException.class);

        verify(full, org.mockito.Mockito.times(5)).existsByTrackingNumber("INC-2026-SAME");
        verify(full, never()).save(any());
        assertThat(auditActions()).containsExactly("PATIENT_INCIDENT_SUBMISSION_FAILED");
        verifyNoInteractions(publisher);
    }
}
