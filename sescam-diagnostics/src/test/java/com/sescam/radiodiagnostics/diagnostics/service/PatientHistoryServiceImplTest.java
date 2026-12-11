package com.sescam.radiodiagnostics.diagnostics.service;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryFilterDTO;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryResultDTO;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticRecordNotFoundException;
import com.sescam.radiodiagnostics.common.diagnostics.EhrDiagnosticHistoryGateway;
import com.sescam.radiodiagnostics.common.diagnostics.EhrReportSyncStatus;
import com.sescam.radiodiagnostics.common.diagnostics.EhrUnavailableException;
import com.sescam.radiodiagnostics.common.diagnostics.ExecutionStatus;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureDetailDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientReportAvailability;
import com.sescam.radiodiagnostics.common.diagnostics.ReportStatus;
import com.sescam.radiodiagnostics.common.diagnostics.UnauthorizedHistoryAccessException;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.diagnostics.domain.DiagnosticReport;
import com.sescam.radiodiagnostics.diagnostics.domain.ProcedureExecution;
import com.sescam.radiodiagnostics.diagnostics.domain.ReportAddendum;
import com.sescam.radiodiagnostics.diagnostics.internal.NoOpEhrDiagnosticHistoryGateway;
import com.sescam.radiodiagnostics.diagnostics.repository.InMemoryExecutionRepository;
import com.sescam.radiodiagnostics.diagnostics.repository.InMemoryReportRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PatientHistoryServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-11-30T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    private AuditService auditService;
    @Mock
    private EhrDiagnosticHistoryGateway failingEhr;

    private InMemoryExecutionRepository executionRepository;
    private InMemoryReportRepository reportRepository;
    private AccessControlService accessControlService;
    private PatientHistoryServiceImpl service;

    @BeforeEach
    void setUp() {
        executionRepository = new InMemoryExecutionRepository();
        reportRepository = new InMemoryReportRepository();
        accessControlService = AccessControlService.standardRolesOnly(); // use default canConsultDiagnosticHistory
        service = new PatientHistoryServiceImpl(executionRepository, reportRepository,
                new NoOpEhrDiagnosticHistoryGateway(), accessControlService, auditService, FIXED_CLOCK);
    }

    private ProcedureExecution saveExecution(String id, String orderId, String patientId,
                                             ModalityType modality, Instant endedAt, ExecutionStatus status) {
        ProcedureExecution exec = new ProcedureExecution(
                id, orderId, patientId, modality.name() + " Exam", modality,
                endedAt.minusSeconds(1800), endedAt, "ROOM-1",
                null, null, null, null, null, true, status,
                status == ExecutionStatus.INCOMPLETE_INCIDENT ? "Aborted" : null,
                List.of(), "dr-1", endedAt);
        return executionRepository.save(exec);
    }

    private DiagnosticReport saveReport(String id, String executionId, String orderId, String patientId,
                                        ReportStatus status, List<ReportAddendum> addenda) {
        DiagnosticReport report = new DiagnosticReport(
                id, executionId, orderId, patientId, "STUDY-" + executionId, "Exam", ModalityType.CT,
                "Findings text", "Conclusion text", false, false, status,
                "rad-1", status == ReportStatus.DRAFT ? null : "SIG-1",
                status == ReportStatus.DRAFT ? null : NOW,
                EhrReportSyncStatus.SYNCED, NOW, 1L, NOW, NOW, addenda);
        return reportRepository.save(report);
    }

    @Test
    void a1EmptyHistoryReturnsEmptyListAndAudits() {
        DiagnosticHistoryResultDTO result = service.listMyHistory(null, "PAT-1", "PATIENT");
        assertTrue(result.items().isEmpty());
        assertFalse(result.ehrIncomplete());
        verify(auditService).recordEvent(any());
    }

    @Test
    void listsCompletedProceduresInReverseChronologicalOrderWithFiltersAndA2DraftConcealed() {
        saveExecution("EXE-OLD", "ORD-1", "PAT-1", ModalityType.X_RAY, Instant.parse("2026-11-10T09:00:00Z"),
                ExecutionStatus.EXECUTED_PENDING_REPORT);
        saveExecution("EXE-NEW", "ORD-2", "PAT-1", ModalityType.CT, Instant.parse("2026-11-28T09:00:00Z"),
                ExecutionStatus.EXECUTED_PENDING_REPORT);
        saveExecution("EXE-ABORT", "ORD-3", "PAT-1", ModalityType.CT, Instant.parse("2026-11-29T09:00:00Z"),
                ExecutionStatus.INCOMPLETE_INCIDENT);
        saveExecution("EXE-OTHER", "ORD-4", "PAT-2", ModalityType.CT, Instant.parse("2026-11-29T10:00:00Z"),
                ExecutionStatus.EXECUTED_PENDING_REPORT);

        // DRAFT report must be concealed as PENDING (A2)
        saveReport("REP-DRAFT", "EXE-NEW", "ORD-2", "PAT-1", ReportStatus.DRAFT, List.of());

        DiagnosticHistoryResultDTO all = service.listMyHistory(null, "PAT-1", "PATIENT");
        assertEquals(2, all.items().size());
        assertEquals("EXE-NEW", all.items().get(0).executionId());
        assertEquals(PatientReportAvailability.PENDING, all.items().get(0).reportStatus());
        assertEquals("EXE-OLD", all.items().get(1).executionId());

        DiagnosticHistoryResultDTO filtered = service.listMyHistory(
                new DiagnosticHistoryFilterDTO(LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 30), ModalityType.CT),
                "PAT-1", "PATIENT");
        assertEquals(1, filtered.items().size());
        assertEquals("EXE-NEW", filtered.items().get(0).executionId());

        PatientProcedureDetailDTO detail = service.getProcedureDetail("EXE-NEW", "PAT-1", "PATIENT");
        assertEquals(PatientReportAvailability.PENDING, detail.reportStatus());
        assertNull(detail.report());
    }

    @Test
    void a3AmendedReportIncludesSignatureAndAddenda() {
        saveExecution("EXE-1", "ORD-1", "PAT-1", ModalityType.CT, Instant.parse("2026-11-28T09:00:00Z"),
                ExecutionStatus.EXECUTED_PENDING_REPORT);
        saveReport("REP-1", "EXE-1", "ORD-1", "PAT-1", ReportStatus.AMENDED, List.of(
                new ReportAddendum("ADD-1", "Clarification", "Clarified nodule size", "rad-1", "SIG-ADD-1", NOW)));

        PatientProcedureDetailDTO detail = service.getProcedureDetail("EXE-1", "PAT-1", "PATIENT");
        assertEquals(PatientReportAvailability.AVAILABLE, detail.reportStatus());
        assertNotNull(detail.report());
        assertTrue(detail.report().amended());
        assertEquals(1, detail.report().addenda().size());
        assertEquals("Clarified nodule size", detail.report().addenda().get(0).content());
    }

    @Test
    void a4EhrUnavailableKeepsLocalDataWithWarning() {
        saveExecution("EXE-1", "ORD-1", "PAT-1", ModalityType.CT, Instant.parse("2026-11-28T09:00:00Z"),
                ExecutionStatus.EXECUTED_PENDING_REPORT);
        when(failingEhr.findExternalReports("PAT-1")).thenThrow(new EhrUnavailableException("EHR timeout"));

        PatientHistoryServiceImpl withFailingEhr = new PatientHistoryServiceImpl(
                executionRepository, reportRepository, failingEhr, accessControlService, auditService, FIXED_CLOCK);

        DiagnosticHistoryResultDTO result = withFailingEhr.listMyHistory(null, "PAT-1", "PATIENT");
        assertEquals(1, result.items().size());
        assertTrue(result.ehrIncomplete());
        assertNotNull(result.ehrWarning());
    }

    @Test
    void a5DeniesOtherPatientsAndNonPatientsAndAuditsAttempt() {
        saveExecution("EXE-2", "ORD-2", "PAT-2", ModalityType.CT, Instant.parse("2026-11-28T09:00:00Z"),
                ExecutionStatus.EXECUTED_PENDING_REPORT);

        assertThrows(UnauthorizedHistoryAccessException.class,
                () -> service.getProcedureDetail("EXE-2", "PAT-1", "PATIENT"));
        assertThrows(UnauthorizedHistoryAccessException.class,
                () -> service.listMyHistory(null, "dr-1", "PHYSICIAN"));
        assertThrows(DiagnosticRecordNotFoundException.class,
                () -> service.getProcedureDetail("UNKNOWN", "PAT-1", "PATIENT"));
        verify(auditService, org.mockito.Mockito.times(3)).recordEvent(any());
    }

    @Test
    void abortsConsultationIfAuditFails() {
        doThrow(new IllegalStateException("audit down")).when(auditService).recordEvent(any());
        assertThrows(IllegalStateException.class, () -> service.listMyHistory(null, "PAT-1", "PATIENT"));
    }
}
