package com.sescam.radiodiagnostics.common.analytics;

import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnalyticsContractsTest {

    @Test
    void reportDtoCopiesNullListsDefensively() {
        OperationalReportDTO dto = new OperationalReportDTO(
                "RPT-1", OperationalReportType.WORKLOAD,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7),
                "CT", null, null,
                ReportDataQualityStatus.EMPTY, "No data",
                false, null, null, null,
                Instant.parse("2026-12-03T10:00:00Z"), "adm-1");

        assertThat(dto.restrictionNotes()).isEmpty();
        assertThat(dto.metrics()).isEmpty();
        assertThat(dto.breakdown()).isEmpty();
    }

    @Test
    void exportFormatsProvideContentTypeAndExtension() {
        assertThat(ReportExportFormat.CSV.extension()).isEqualTo("csv");
        assertThat(ReportExportFormat.CSV.contentType()).contains("text/csv");
        assertThat(ReportExportFormat.JSON.extension()).isEqualTo("json");
        assertThat(ReportExportFormat.JSON.contentType()).contains("application/json");
    }

    @Test
    void exceptionsExposeErrorCodesAndInvalidFields() {
        InvalidReportFilterException invalid = new InvalidReportFilterException("bad", List.of("fromDate"));
        assertThat(invalid.getCode()).isEqualTo(OperationalReportErrorCode.INVALID_REPORT_FILTER);
        assertThat(invalid.getInvalidFields()).containsExactly("fromDate");
        assertThat(new InvalidReportFilterException("bad", null).getInvalidFields()).isEmpty();

        assertThat(new UnauthorizedReportAccessException("denied").getCode())
                .isEqualTo(OperationalReportErrorCode.UNAUTHORIZED_REPORT_ACCESS);
        assertThat(new ReportingSourceUnavailableException("down", new RuntimeException()).getCode())
                .isEqualTo(OperationalReportErrorCode.SERVICE_UNAVAILABLE);
        assertThat(new ReportExportException("fail", new RuntimeException()).getCode())
                .isEqualTo(OperationalReportErrorCode.REPORT_EXPORT_FAILED);
    }

    @Test
    void accessControlAllowsAdmissionsAndRefusesSystemAdministrator() {
        AccessControlService ac = AccessControlService.standardRolesOnly();
        assertThat(ac.canGenerateOperationalReports("adm-1", "ADMISSIONS_STAFF")).isTrue();
        assertThat(ac.canGenerateOperationalReports("adm-2", "RECEPTIONIST")).isFalse(); // not a standard role (ADR-020)
        assertThat(ac.canGenerateOperationalReports("admin-1", "SYSTEM_ADMINISTRATOR")).isFalse();
        assertThat(ac.canGenerateOperationalReports("dr-1", "PHYSICIAN")).isFalse();
        assertThat(ac.canGenerateOperationalReports("", "ADMISSIONS_STAFF")).isFalse();
    }
}
