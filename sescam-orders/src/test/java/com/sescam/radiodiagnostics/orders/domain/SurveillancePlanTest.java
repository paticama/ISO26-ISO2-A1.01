package com.sescam.radiodiagnostics.orders.domain;

import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class SurveillancePlanTest {

    private static SurveillancePlan.Details details(String override, String report) {
        return new SurveillancePlan.Details("PAT-1", "XR-CHEST", "Chest X-ray", null, "Nodule", "i", "j",
                PriorityLevel.ROUTINE, RecurrenceInterval.SIX_MONTHS, false, null, override, report, " ");
    }

    @Test
    @DisplayName("Follow-ups are kept in due-date order and start QUEUED; blank links become null")
    void ordersFollowUps() {
        SurveillancePlan plan = new SurveillancePlan("SVP-1", "SVP-2026-1", details("  ", "REP-1"), "dr-1",
                Instant.parse("2026-12-02T09:00:00Z"), LocalDate.of(2026, 12, 2),
                List.of(new FollowUpOccurrence(2, LocalDate.of(2027, 12, 2)),
                        new FollowUpOccurrence(1, LocalDate.of(2027, 6, 2))));

        SurveillancePlanDTO dto = plan.toDTO();
        assertThat(dto.followUps()).extracting(f -> f.sequence()).containsExactly(1, 2);
        assertThat(dto.followUps()).allMatch(f -> f.status() == FollowUpStatus.QUEUED);
        assertThat(dto.overrideApproved()).isFalse();
        assertThat(dto.overrideJustification()).isNull();
        assertThat(dto.sourceReportId()).isEqualTo("REP-1");
        assertThat(dto.baselineOrderId()).isNull();
        assertThat(plan.getSurveillanceProtocol()).isEqualTo("Nodule");
    }

    @Test
    @DisplayName("A plan needs at least one follow-up and its mandatory data")
    void invariants() {
        assertThatIllegalArgumentException().isThrownBy(() -> new SurveillancePlan("SVP-1", "N", details(null, null),
                "dr-1", Instant.now(), LocalDate.now(), List.of()));
        assertThatNullPointerException().isThrownBy(() -> new SurveillancePlan("SVP-1", "N", null,
                "dr-1", Instant.now(), LocalDate.now(), List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new FollowUpOccurrence(0, LocalDate.now()));
        assertThatNullPointerException().isThrownBy(() -> new FollowUpOccurrence(1, null));
    }
}
