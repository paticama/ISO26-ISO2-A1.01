package com.sescam.radiodiagnostics.orders.domain;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.OrderHistoryEntryDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class DiagnosticOrderTrackingTest {

    private static final Instant T0 = Instant.parse("2026-12-01T09:00:00Z");
    private static final LocalDateTime SLOT = LocalDateTime.of(2026, 12, 10, 9, 30);

    private static DiagnosticOrder order() {
        return new DiagnosticOrder("ORD-1", "PHY-2026-1", "PAT-1", "XR-CHEST", "Chest X-ray", ModalityType.X_RAY,
                "cough", "rule out pneumonia", PriorityLevel.ROUTINE, false, null, null, "dr-1", T0);
    }

    @Test
    @DisplayName("A new order has a CREATED history entry and is modifiable")
    void created() {
        OrderTrackingDTO dto = order().toTrackingDTO();
        assertThat(dto.history()).extracting(OrderHistoryEntryDTO::event).containsExactly("CREATED");
        assertThat(dto.modifiable()).isTrue();
        assertThat(dto.appointment()).isNull();
    }

    @Test
    @DisplayName("Full life cycle: scheduled, executed, reported; each step raises the version")
    void lifeCycle() {
        DiagnosticOrder order = order();
        assertThat(order.assignAppointment("BK-1", "SL-1", SLOT, T0.plusSeconds(60))).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.SCHEDULED);
        assertThat(order.getAppointment().scheduledStart()).isEqualTo(SLOT);
        assertThat(order.assignAppointment("BK-1", "SL-1", SLOT, T0.plusSeconds(61))).isFalse();
        assertThat(order.recordReport(T0)).isFalse();

        assertThat(order.recordExecution(true, null, T0.plusSeconds(120))).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.EXECUTED_PENDING_REPORT);
        assertThat(order.isModifiable()).isFalse();
        assertThat(order.recordExecution(true, null, T0)).isFalse();
        assertThat(order.assignAppointment("BK-2", "SL-2", SLOT, T0)).isFalse();

        assertThat(order.recordReport(T0.plusSeconds(180))).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.REPORTED);
        assertThat(order.getVersion()).isEqualTo(4L);
        assertThat(order.getHistory()).extracting(OrderHistoryEntryDTO::event)
                .containsExactly("CREATED", "APPOINTMENT_ASSIGNED", "EXECUTED", "REPORTED");
    }

    @Test
    @DisplayName("A cancelled booking sends the order back to waiting; other bookings are ignored")
    void released() {
        DiagnosticOrder order = order();
        assertThat(order.releaseAppointment("BK-1", T0)).isFalse();
        order.assignAppointment("BK-1", "SL-1", SLOT, T0);
        assertThat(order.releaseAppointment("BK-OTHER", T0)).isFalse();
        assertThat(order.releaseAppointment("BK-1", T0)).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_SCHEDULING);
        assertThat(order.getAppointment()).isNull();
    }

    @Test
    @DisplayName("An aborted procedure can be booked again")
    void incident() {
        DiagnosticOrder order = order();
        order.assignAppointment("BK-1", "SL-1", SLOT, T0);
        assertThat(order.recordExecution(false, "Patient fainted", T0)).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.INCOMPLETE_INCIDENT);
        assertThat(order.getAppointment()).isNull();
        assertThat(order.assignAppointment("BK-2", "SL-2", SLOT.plusDays(1), T0)).isTrue();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.SCHEDULED);
    }

    @Test
    @DisplayName("3a: modify changes only the given fields and records them; nothing to change leaves it untouched")
    void modify() {
        DiagnosticOrder order = order();
        assertThat(order.modify(PriorityLevel.ROUTINE, " ", "rule out pneumonia", "r", "dr-1", T0)).isEmpty();
        assertThat(order.getVersion()).isEqualTo(1L);

        assertThat(order.modify(PriorityLevel.STAT_URGENT, " worse cough ", null, "worsening", "dr-1", T0))
                .containsExactly("priority ROUTINE -> STAT_URGENT", "clinicalIndication");
        assertThat(order.getPriority()).isEqualTo(PriorityLevel.STAT_URGENT);
        assertThat(order.getClinicalIndication()).isEqualTo("worse cough");
        assertThat(order.getClinicalJustification()).isEqualTo("rule out pneumonia");
        assertThat(order.getVersion()).isEqualTo(2L);
        assertThat(order.getHistory().get(1).detail()).contains("Reason: worsening");
    }

    @Test
    @DisplayName("3a: a cancelled or executed order cannot change")
    void cancelAndFinalStates() {
        DiagnosticOrder order = order();
        order.assignAppointment("BK-1", "SL-1", SLOT, T0);
        order.cancel(" not needed ", "dr-1", T0);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.getCancellationReason()).isEqualTo("not needed");
        assertThat(order.getAppointment()).isNull();
        assertThat(order.recordExecution(true, null, T0)).isFalse();
        assertThatIllegalStateException().isThrownBy(() -> order.cancel("again", "dr-1", T0));
        assertThatIllegalStateException().isThrownBy(
                () -> order.modify(PriorityLevel.STAT_URGENT, null, null, "r", "dr-1", T0));
    }
}
