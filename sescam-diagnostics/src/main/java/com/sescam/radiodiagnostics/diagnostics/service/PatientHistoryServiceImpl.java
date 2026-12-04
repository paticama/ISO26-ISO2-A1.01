package com.sescam.radiodiagnostics.diagnostics.service;

import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryFilterDTO;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryResultDTO;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticRecordNotFoundException;
import com.sescam.radiodiagnostics.common.diagnostics.EhrDiagnosticHistoryGateway;
import com.sescam.radiodiagnostics.common.diagnostics.EhrUnavailableException;
import com.sescam.radiodiagnostics.common.diagnostics.ExecutionRecordDTO;
import com.sescam.radiodiagnostics.common.diagnostics.ExecutionStatus;
import com.sescam.radiodiagnostics.common.diagnostics.PatientDiagnosticReportDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureDetailDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureHistoryDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientReportAvailability;
import com.sescam.radiodiagnostics.common.diagnostics.ReportDTO;
import com.sescam.radiodiagnostics.common.diagnostics.ReportStatus;
import com.sescam.radiodiagnostics.common.diagnostics.UnauthorizedHistoryAccessException;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.diagnostics.domain.DiagnosticReport;
import com.sescam.radiodiagnostics.diagnostics.domain.ProcedureExecution;
import com.sescam.radiodiagnostics.diagnostics.repository.ExecutionRepository;
import com.sescam.radiodiagnostics.diagnostics.repository.ReportRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Realization of UC-PAT-02: Consult My Diagnostic History and Reports (C7 v1.2.0).
 */
public class PatientHistoryServiceImpl implements PatientHistoryService {

    private static final String EHR_WARNING = "Hospital EHR is currently unavailable; external records may be incomplete.";

    private final ExecutionRepository executionRepository;
    private final ReportRepository reportRepository;
    private final EhrDiagnosticHistoryGateway ehrGateway;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final Clock clock;

    public PatientHistoryServiceImpl(ExecutionRepository executionRepository,
                                     ReportRepository reportRepository,
                                     EhrDiagnosticHistoryGateway ehrGateway,
                                     AccessControlService accessControlService,
                                     AuditService auditService) {
        this(executionRepository, reportRepository, ehrGateway, accessControlService, auditService, Clock.systemUTC());
    }

    public PatientHistoryServiceImpl(ExecutionRepository executionRepository,
                                     ReportRepository reportRepository,
                                     EhrDiagnosticHistoryGateway ehrGateway,
                                     AccessControlService accessControlService,
                                     AuditService auditService,
                                     Clock clock) {
        this.executionRepository = Objects.requireNonNull(executionRepository);
        this.reportRepository = Objects.requireNonNull(reportRepository);
        this.ehrGateway = Objects.requireNonNull(ehrGateway);
        this.accessControlService = Objects.requireNonNull(accessControlService);
        this.auditService = Objects.requireNonNull(auditService);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public DiagnosticHistoryResultDTO listMyHistory(DiagnosticHistoryFilterDTO filter,
                                                    String actorId, String actorRole) {
        ensureAuthorized(actorId, actorRole, null);
        String patientId = actorId.trim();

        EhrFetchResult ehr = fetchExternalReports(patientId);
        List<PatientProcedureHistoryDTO> items = executionRepository.findByPatientId(patientId).stream()
                .map(ProcedureExecution::toDTO)
                .filter(e -> e.status() == ExecutionStatus.EXECUTED_PENDING_REPORT)
                .filter(e -> matchesFilter(e, filter))
                .sorted(Comparator.comparing(ExecutionRecordDTO::endedAt).reversed())
                .map(e -> toHistoryItem(e, ehr.byExecutionId()))
                .toList();

        audit("DIAGNOSTIC_HISTORY_VIEWED", patientId, patientId,
                items.size() + " completed procedures viewed");
        return new DiagnosticHistoryResultDTO(items, ehr.incomplete(), ehr.warning());
    }

    @Override
    public PatientProcedureDetailDTO getProcedureDetail(String executionId, String actorId, String actorRole) {
        ensureAuthorized(actorId, actorRole, executionId);
        String patientId = actorId.trim();

        if (executionId == null || executionId.isBlank()) {
            auditRefusal("DIAGNOSTIC_HISTORY_NOT_FOUND", patientId, null, "Missing executionId");
            throw new DiagnosticRecordNotFoundException("Procedure execution id is mandatory.");
        }
        String trimmedId = executionId.trim();
        ProcedureExecution execution = executionRepository.findById(trimmedId).orElse(null);
        if (execution == null) {
            auditRefusal("DIAGNOSTIC_HISTORY_NOT_FOUND", patientId, trimmedId, "Procedure execution not found");
            throw new DiagnosticRecordNotFoundException("Procedure execution '" + trimmedId + "' was not found.");
        }
        if (!patientId.equals(execution.getPatientId())) {
            auditRefusal("DIAGNOSTIC_HISTORY_ACCESS_DENIED", patientId, trimmedId,
                    "Attempted access to procedure owned by " + execution.getPatientId());
            throw new UnauthorizedHistoryAccessException("You are not authorized to access this diagnostic record.");
        }

        ExecutionRecordDTO execDto = execution.toDTO();
        EhrFetchResult ehr = fetchExternalReports(patientId);
        PatientDiagnosticReportDTO visibleReport = resolveVisibleReport(trimmedId, ehr.byExecutionId());
        PatientReportAvailability availability = visibleReport != null
                ? PatientReportAvailability.AVAILABLE
                : PatientReportAvailability.PENDING;

        audit("DIAGNOSTIC_REPORT_CONSULTED", patientId, trimmedId,
                "Consulted procedure " + trimmedId + " (reportStatus=" + availability + ")");

        return new PatientProcedureDetailDTO(
                execDto.executionId(),
                execDto.orderId(),
                execDto.examTypeName(),
                execDto.modality(),
                execDto.endedAt(),
                execDto.roomEquipmentId(),
                execDto.recordedBy(),
                availability,
                visibleReport,
                ehr.incomplete(),
                ehr.warning()
        );
    }

    private PatientProcedureHistoryDTO toHistoryItem(ExecutionRecordDTO exec,
                                                     Map<String, PatientDiagnosticReportDTO> externalByExec) {
        PatientReportAvailability status = resolveVisibleReport(exec.executionId(), externalByExec) != null
                ? PatientReportAvailability.AVAILABLE
                : PatientReportAvailability.PENDING;
        return new PatientProcedureHistoryDTO(
                exec.executionId(),
                exec.orderId(),
                exec.examTypeName(),
                exec.modality(),
                exec.endedAt(),
                exec.roomEquipmentId(),
                status
        );
    }

    private PatientDiagnosticReportDTO resolveVisibleReport(String executionId,
                                                            Map<String, PatientDiagnosticReportDTO> externalByExec) {
        DiagnosticReport local = reportRepository.findByExecutionId(executionId).orElse(null);
        if (local != null) {
            ReportDTO dto = local.toDTO();
            if (dto.status() == ReportStatus.FINALIZED || dto.status() == ReportStatus.AMENDED) {
                return new PatientDiagnosticReportDTO(
                        dto.reportId(),
                        dto.executionId(),
                        dto.findings(),
                        dto.conclusion(),
                        dto.authorPhysicianId(),
                        dto.signedAt(),
                        dto.status() == ReportStatus.AMENDED,
                        dto.addendums()
                );
            }
            // A2: DRAFT reports are never visible to the patient.
            return null;
        }
        return externalByExec.get(executionId);
    }

    private EhrFetchResult fetchExternalReports(String patientId) {
        try {
            List<PatientDiagnosticReportDTO> external = ehrGateway.findExternalReports(patientId);
            Map<String, PatientDiagnosticReportDTO> byExec = external == null ? Map.of() : external.stream()
                    .filter(r -> r.executionId() != null)
                    .collect(Collectors.toMap(PatientDiagnosticReportDTO::executionId, Function.identity(), (a, b) -> a));
            return new EhrFetchResult(byExec, false, null);
        } catch (EhrUnavailableException ex) {
            return new EhrFetchResult(Map.of(), true, EHR_WARNING);
        }
    }

    private static boolean matchesFilter(ExecutionRecordDTO exec, DiagnosticHistoryFilterDTO filter) {
        if (filter == null) {
            return true;
        }
        if (filter.modality() != null && exec.modality() != filter.modality()) {
            return false;
        }
        LocalDate execDate = exec.endedAt().atZone(ZoneOffset.UTC).toLocalDate();
        if (filter.from() != null && execDate.isBefore(filter.from())) {
            return false;
        }
        return filter.to() == null || !execDate.isAfter(filter.to());
    }

    private void ensureAuthorized(String actorId, String actorRole, String targetId) {
        if (actorId == null || actorId.isBlank()
                || !accessControlService.canConsultDiagnosticHistory(actorId, actorRole)) {
            auditRefusal("DIAGNOSTIC_HISTORY_ACCESS_DENIED", actorId, targetId, "Role: " + actorRole);
            throw new UnauthorizedHistoryAccessException("Role '" + actorRole + "' may not consult patient diagnostic history.");
        }
    }

    private void audit(String action, String actorId, String targetId, String details) {
        auditService.recordEvent(new AuditEventDTO(action, actorId, targetId, null, null, details, clock.instant()));
    }

    private void auditRefusal(String action, String actorId, String targetId, String details) {
        try {
            audit(action, actorId, targetId, details);
        } catch (RuntimeException ignored) {
            // Best-effort refusal audit so the domain error still reaches the caller.
        }
    }

    private record EhrFetchResult(
            Map<String, PatientDiagnosticReportDTO> byExecutionId,
            boolean incomplete,
            String warning
    ) {
    }
}
