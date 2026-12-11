package com.sescam.radiodiagnostics.orders.service;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineService;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineNotFoundException;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.ConsentAndPreparationDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpBookingLookupGateway;
import com.sescam.radiodiagnostics.common.orders.FollowUpNotFoundException;
import com.sescam.radiodiagnostics.common.orders.LinkedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpDetailDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpSummaryDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedFollowUpAccessException;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PatientFollowUpServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");

    private InMemorySurveillancePlanRepository planRepository;
    private ClinicalGuidelineService guidelineService;
    private FollowUpBookingLookupGateway bookingLookup;
    private AccessControlService accessControl;
    private AuditService auditService;
    private PatientFollowUpServiceImpl service;

    @BeforeEach
    void setUp() {
        planRepository = new InMemorySurveillancePlanRepository();
        guidelineService = mock(ClinicalGuidelineService.class);
        bookingLookup = mock(FollowUpBookingLookupGateway.class);
        accessControl = AccessControlService.standardRolesOnly();
        auditService = mock(AuditService.class);
        when(bookingLookup.findBookingForFollowUp(anyString(), anyString(), anyString())).thenReturn(Optional.empty());
        configureStubGuidelines();

        service = new PatientFollowUpServiceImpl(
                planRepository, guidelineService, bookingLookup, accessControl, auditService,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private void configureStubGuidelines() {
        ClinicalGuidelineSummaryDTO pnSummary = new ClinicalGuidelineSummaryDTO(
                "GL-PN-2", "Pulmonary nodule surveillance", "Pulmonary Nodule Surveillance Guide",
                "2.0", LocalDate.of(2026, 9, 15));
        ClinicalGuidelineDTO pnFull = new ClinicalGuidelineDTO(
                "GL-PN-2", "Pulmonary nodule surveillance", "Pulmonary Nodule Surveillance Guide",
                "2.0", LocalDate.of(2026, 9, 15),
                "Updated Fleischner surveillance guidance.",
                "This guideline is informational and does not replace clinical advice.");
        ClinicalGuidelineDTO oncFull = new ClinicalGuidelineDTO(
                "GL-ONC-1", "Oncological restaging", "Oncological Restaging Guide",
                "1.0", LocalDate.of(2026, 4, 1),
                "Restaging preparation guidance.",
                "This guideline is informational and does not replace clinical advice.");

        when(guidelineService.listPublishedGuidelinesForProtocol(anyString())).thenReturn(List.of());
        when(guidelineService.listPublishedGuidelinesForProtocol("Pulmonary nodule surveillance"))
                .thenReturn(List.of(pnSummary));
        when(guidelineService.getPublishedGuideline(anyString())).thenAnswer(inv -> {
            String id = inv.getArgument(0);
            if ("GL-PN-2".equals(id)) {
                return pnFull;
            }
            if ("GL-ONC-1".equals(id)) {
                return oncFull;
            }
            throw new GuidelineNotFoundException(id, "Clinical guideline '" + id + "' is not available.");
        });
    }

    private SurveillancePlan savePlan(String id, String number, String patientId, String protocol,
                                      RecurrenceInterval interval, LocalDate dueDate) {
        SurveillancePlan.Details details = new SurveillancePlan.Details(
                patientId, "XR-CHEST", "Chest X-Ray", ModalityType.X_RAY, protocol,
                "Routine follow-up", "Clinical monitoring", PriorityLevel.ROUTINE, interval,
                false, new ConsentAndPreparationDTO(false, null, "Bring prior studies", false, false),
                null, null, null);
        SurveillancePlan plan = new SurveillancePlan(
                id, number, details, "dr-1", NOW, LocalDate.of(2026, 12, 1),
                List.of(new FollowUpOccurrence(1, dueDate)));
        return planRepository.save(plan);
    }

    @Test
    @DisplayName("Main flow / AC2: lists only authenticated patient's follow-ups ordered by next due date with status")
    void listsOwnFollowUpsOrderedByDueDate() {
        savePlan("SVP-LATE", "SVP-2026-2", "PAT-1", "Pulmonary nodule surveillance",
                RecurrenceInterval.SIX_MONTHS, LocalDate.of(2027, 6, 1));
        savePlan("SVP-SOON", "SVP-2026-1", "PAT-1", "Oncological restaging",
                RecurrenceInterval.THREE_MONTHS, LocalDate.of(2026, 12, 20));
        savePlan("SVP-OTHER", "SVP-2026-3", "PAT-2", "Periodic screening",
                RecurrenceInterval.TWELVE_MONTHS, LocalDate.of(2026, 12, 10));

        List<PatientFollowUpSummaryDTO> result = service.listMyFollowUps("PAT-1", "PATIENT");
        assertEquals(2, result.size());
        assertEquals("SVP-SOON", result.get(0).planId());
        assertEquals(PatientFollowUpStatus.PENDING_BOOKING, result.get(0).status());
        assertEquals("SVP-LATE", result.get(1).planId());
        assertEquals(PatientFollowUpStatus.PLANNED, result.get(1).status());
        assertEquals(RecurrenceInterval.SIX_MONTHS, result.get(1).recurrenceInterval());
    }

    @Test
    @DisplayName("A1: returns empty list when patient has no planned follow-ups")
    void a1NoFollowUpsReturnsEmptyList() {
        List<PatientFollowUpSummaryDTO> result = service.listMyFollowUps("PAT-EMPTY", "PATIENT");
        assertTrue(result.isEmpty());
        verify(auditService).recordEvent(any(AuditEventDTO.class));
    }

    @Test
    @DisplayName("A2 / AC3: booked follow-up shows Booked status and links to bookingId, Completed when executed")
    void a2LinkedBookedAndCompletedFollowUp() {
        savePlan("SVP-BKG", "SVP-2026-10", "PAT-1", "Pulmonary nodule surveillance",
                RecurrenceInterval.THREE_MONTHS, LocalDate.of(2027, 3, 1));
        LinkedAppointmentDTO booked = new LinkedAppointmentDTO(
                "BKG-500", LocalDateTime.of(2027, 3, 1, 9, 30), "LOC-1", "ROOM-CT-1", BookingStatus.BOOKED);
        when(bookingLookup.findBookingForFollowUp("PAT-1", "SVP-BKG", "SVP-2026-10"))
                .thenReturn(Optional.of(booked));

        PatientFollowUpDetailDTO detail = service.getMyFollowUpDetail("SVP-BKG", "PAT-1", "PATIENT");
        assertEquals(PatientFollowUpStatus.BOOKED, detail.status());
        assertNotNull(detail.linkedAppointment());
        assertEquals("BKG-500", detail.linkedAppointment().bookingId());
        assertEquals(1, detail.guidelines().size());
        assertEquals("GL-PN-2", detail.guidelines().get(0).guidelineId());

        // Executed booking maps to COMPLETED
        LinkedAppointmentDTO executed = new LinkedAppointmentDTO(
                "BKG-500", LocalDateTime.of(2027, 3, 1, 9, 30), "LOC-1", "ROOM-CT-1", BookingStatus.EXECUTED);
        when(bookingLookup.findBookingForFollowUp("PAT-1", "SVP-BKG", "SVP-2026-10"))
                .thenReturn(Optional.of(executed));
        assertEquals(PatientFollowUpStatus.COMPLETED,
                service.getMyFollowUpDetail("SVP-BKG", "PAT-1", "PATIENT").status());
    }

    @Test
    @DisplayName("A3: follow-up protocol without guidelines returns empty guideline list")
    void a3NoGuidelinesForProtocol() {
        savePlan("SVP-NOGL", "SVP-2026-11", "PAT-1", "Custom niche protocol",
                RecurrenceInterval.SIX_MONTHS, LocalDate.of(2027, 6, 1));

        PatientFollowUpDetailDTO detail = service.getMyFollowUpDetail("SVP-NOGL", "PAT-1", "PATIENT");
        assertTrue(detail.guidelines().isEmpty());
        assertNull(detail.linkedAppointment());
    }

    @Test
    @DisplayName("Steps 7-9 & A4 / AC4: retrieves current published guideline and rejects withdrawn or superseded versions")
    void a4ReturnsCurrentPublishedGuidelineAndRejectsWithdrawnOrUnlinked() {
        savePlan("SVP-PN", "SVP-2026-12", "PAT-1", "Pulmonary nodule surveillance",
                RecurrenceInterval.SIX_MONTHS, LocalDate.of(2027, 6, 1));

        ClinicalGuidelineDTO gl = service.getGuidelineForFollowUp("SVP-PN", "GL-PN-2", "PAT-1", "PATIENT");
        assertEquals("2.0", gl.version());
        assertEquals(LocalDate.of(2026, 9, 15), gl.publishedDate());

        // Superseded v1.0, withdrawn, draft, and unrelated protocol guideline are all rejected
        assertThrows(GuidelineNotFoundException.class,
                () -> service.getGuidelineForFollowUp("SVP-PN", "GL-PN-1", "PAT-1", "PATIENT"));
        assertThrows(GuidelineNotFoundException.class,
                () -> service.getGuidelineForFollowUp("SVP-PN", "GL-PN-OLD", "PAT-1", "PATIENT"));
        assertThrows(GuidelineNotFoundException.class,
                () -> service.getGuidelineForFollowUp("SVP-PN", "GL-ONC-1", "PAT-1", "PATIENT"));
        assertThrows(GuidelineNotFoundException.class,
                () -> service.getGuidelineForFollowUp("SVP-PN", " ", "PAT-1", "PATIENT"));
    }

    @Test
    @DisplayName("A5 / AC1: accessing another patient's follow-up or non-patient role is denied and audited")
    void a5DeniesOtherPatientAndNonPatientRolesWithAudit() {
        savePlan("SVP-OWNED", "SVP-2026-13", "PAT-1", "Pulmonary nodule surveillance",
                RecurrenceInterval.SIX_MONTHS, LocalDate.of(2027, 6, 1));

        assertThrows(UnauthorizedFollowUpAccessException.class,
                () -> service.getMyFollowUpDetail("SVP-OWNED", "PAT-2", "PATIENT"));
        assertThrows(UnauthorizedFollowUpAccessException.class,
                () -> service.getGuidelineForFollowUp("SVP-OWNED", "GL-PN-2", "PAT-2", "PATIENT"));
        assertThrows(UnauthorizedFollowUpAccessException.class,
                () -> service.listMyFollowUps("dr-1", "PHYSICIAN"));

        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService, org.mockito.Mockito.times(3)).recordEvent(captor.capture());
        assertTrue(captor.getAllValues().stream().allMatch(e -> "FOLLOW_UP_ACCESS_DENIED".equals(e.action())));
    }

    @Test
    @DisplayName("Missing follow-up throws FOLLOW_UP_NOT_FOUND and refusal survives audit failure")
    void missingFollowUpAndBestEffortAuditOnRefusal() {
        doThrow(new IllegalStateException("audit down")).when(auditService).recordEvent(any());
        assertThrows(FollowUpNotFoundException.class,
                () -> service.getMyFollowUpDetail("SVP-MISSING", "PAT-1", "PATIENT"));
        assertThrows(FollowUpNotFoundException.class,
                () -> service.getMyFollowUpDetail(" ", "PAT-1", "PATIENT"));
    }
}
