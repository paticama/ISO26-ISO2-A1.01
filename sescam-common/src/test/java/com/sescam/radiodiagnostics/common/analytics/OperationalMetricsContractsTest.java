package com.sescam.radiodiagnostics.common.analytics;

import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class OperationalMetricsContractsTest {

    @Test
    void metricsCopyNullListsDefensively() {
        OperationalMetricsDTO dto = new OperationalMetricsDTO("OPM-1", LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 7), null, null, null, "phy-1", ReportDataQualityStatus.EMPTY, "NO_DATA",
                0, 0, 0, 0, 0,
                WaitingTimeMetricDTO.empty("a", "A"), WaitingTimeMetricDTO.empty("b", "B"),
                WaitingTimeMetricDTO.empty("c", "C"), null, null,
                new FollowUpAdherenceDTO(true, 0, 0, 0, 0, 0.0, 14, null), Instant.parse("2026-12-08T10:00:00Z"));

        assertThat(dto.workloadByModality()).isEmpty();
        assertThat(dto.resourceUtilization()).isEmpty();
        assertThat(dto.hasNoData()).isTrue();
        assertThat(dto.prescriptionToExecution().sampleSize()).isZero();
    }

    @Test
    void followUpSnapshotCopiesNullBookings() {
        FollowUpSnapshotDTO f = new FollowUpSnapshotDTO("P", 1, "CT", null, null, LocalDate.of(2026, 12, 1),
                FollowUpStatus.QUEUED, null);
        assertThat(f.planBookingDates()).isEmpty();
        assertThat(MetricsFilterDTO.MAX_RANGE_DAYS).isEqualTo(366);
    }
}
