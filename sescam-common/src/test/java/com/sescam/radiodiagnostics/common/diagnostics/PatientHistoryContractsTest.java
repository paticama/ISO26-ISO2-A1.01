package com.sescam.radiodiagnostics.common.diagnostics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PatientHistoryContractsTest {

    @Test
    void dtosExceptionsEnumsAndAccessControlCoverAllBranches() {
        assertEquals(2, PatientReportAvailability.values().length);
        assertEquals(4, DiagnosticHistoryErrorCode.values().length);

        assertEquals(DiagnosticHistoryErrorCode.RECORD_NOT_FOUND,
                new DiagnosticRecordNotFoundException("missing").getCode());
        assertEquals(DiagnosticHistoryErrorCode.ACCESS_DENIED,
                new UnauthorizedHistoryAccessException("denied").getCode());
        assertEquals(DiagnosticHistoryErrorCode.REPORT_NOT_AVAILABLE,
                new ReportNotAvailableException("pending").getCode());
        assertEquals(DiagnosticHistoryErrorCode.EHR_UNAVAILABLE,
                new EhrUnavailableException("down").getCode());

        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        var report = new PatientDiagnosticReportDTO("REP-1", "EXE-1", "Normal", "No findings",
                "rad-1", now, true, null);
        assertTrue(report.addenda().isEmpty());

        var item = new PatientProcedureHistoryDTO("EXE-1", "ORD-1", "Chest CT",
                ModalityType.CT, now, "CT-Room-1", PatientReportAvailability.AVAILABLE);
        var result = new DiagnosticHistoryResultDTO(List.of(item), false, null);
        assertEquals(1, result.items().size());
        assertTrue(new DiagnosticHistoryResultDTO(null, true, "EHR down").items().isEmpty());

        var detail = new PatientProcedureDetailDTO("EXE-1", "ORD-1", "Chest CT",
                ModalityType.CT, now, "CT-Room-1", "dr-1", PatientReportAvailability.AVAILABLE,
                report, false, null);
        assertEquals("EXE-1", detail.executionId());

        var filter = new DiagnosticHistoryFilterDTO(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), ModalityType.CT);
        assertEquals(ModalityType.CT, filter.modality());

        AccessControlService rbac = AccessControlService.standardRolesOnly();
        assertTrue(rbac.canConsultDiagnosticHistory("PAT-1", "PATIENT"));
        assertFalse(rbac.canConsultDiagnosticHistory("dr-1", "PHYSICIAN"));
        assertFalse(rbac.canConsultDiagnosticHistory("", "PATIENT"));
    }
}
