package com.sescam.radiodiagnostics.common.analytics;

import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class UsageStatisticsContractsTest {

    private final AccessControlService access = new AccessControlService() {
        @Override
        public boolean canManageConfiguration(String actorId, String role) {
            return false;
        }
    };

    @Test
    void reportDtoCopiesNullListsDefensively() {
        UsageReportDTO dto = new UsageReportDTO("USG-1", UsageReportType.SYSTEM_ACTIVITY,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), UsageGrouping.DAY, null,
                ReportDataQualityStatus.EMPTY, "none", null, null, null,
                Instant.parse("2026-12-08T10:00:00Z"), "admin-1");

        assertThat(dto.coverageNotes()).isEmpty();
        assertThat(dto.metrics()).isEmpty();
        assertThat(dto.breakdown()).isEmpty();
    }

    @Test
    void reportDtoDoesNotShareTheCallersLists() {
        List<String> notes = new ArrayList<>(List.of("a"));
        UsageReportDTO dto = new UsageReportDTO("USG-1", UsageReportType.ACCESS_DENIALS,
                LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), UsageGrouping.MODULE, UsageModule.ORDERS,
                ReportDataQualityStatus.INCOMPLETE, "x", notes, List.of(), List.of(),
                Instant.parse("2026-12-08T10:00:00Z"), "admin-1");
        notes.add("b");

        assertThat(dto.coverageNotes()).containsExactly("a");
    }

    @Test
    void eventBatchCopiesListsAndTreatsNullAsEmpty() {
        UsageEventBatchDTO empty = new UsageEventBatchDTO(null, null);
        assertThat(empty.events()).isEmpty();
        assertThat(empty.unreadDays()).isEmpty();

        List<UsageEventDTO> events = new ArrayList<>(
                List.of(new UsageEventDTO(Instant.parse("2026-12-01T10:00:00Z"), "u1", "ORDER_CREATED")));
        UsageEventBatchDTO batch = new UsageEventBatchDTO(events, List.of(LocalDate.of(2026, 12, 2)));
        events.clear();

        assertThat(batch.events()).hasSize(1);
        assertThat(batch.unreadDays()).containsExactly(LocalDate.of(2026, 12, 2));
    }

    @Test
    void periodLimitMatchesTheAuditSearchLimit() {
        assertThat(UsageReportRequestDTO.MAX_PERIOD_DAYS).isEqualTo(31);
    }

    @Test
    void administratorRolesMayViewUsageStatistics() {
        assertThat(access.canViewUsageStatistics("a1", "SYSTEM_ADMINISTRATOR")).isTrue();
        assertThat(access.canViewUsageStatistics("a1", " admin ")).isTrue();
        assertThat(access.canViewUsageStatistics("a1", "administrator")).isTrue();
    }

    @Test
    void otherRolesAndMissingIdentityAreRefused() {
        assertThat(access.canViewUsageStatistics("a1", "COMPLIANCE_REVIEWER")).isFalse();
        assertThat(access.canViewUsageStatistics("a1", "ADMISSIONS_STAFF")).isFalse();
        assertThat(access.canViewUsageStatistics("a1", "SUPERADMIN")).isFalse();
        assertThat(access.canViewUsageStatistics(" ", "SYSTEM_ADMINISTRATOR")).isFalse();
        assertThat(access.canViewUsageStatistics(null, "SYSTEM_ADMINISTRATOR")).isFalse();
        assertThat(access.canViewUsageStatistics("a1", null)).isFalse();
    }
}
