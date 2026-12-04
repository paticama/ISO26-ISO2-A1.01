package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class OrderTrackingFormsTest {

    static final OrderResponseDTO ORDER = new OrderResponseDTO("ORD-1", "PHY-2026-AB12CD34", "PAT-1", "MR-BRAIN",
            "Brain MRI", ModalityType.MRI, "headache", "rule out mass", PriorityLevel.ROUTINE, OrderStatus.SCHEDULED,
            false, null, false, null, "dr-1", Instant.parse("2026-11-25T10:15:30Z"), 3);

    @Test
    void filterAcceptsEmptyAndValidValuesAndBuildsTheFilter() {
        OrderFilterForm form = new OrderFilterForm();
        assertThat(form.validate()).isEmpty();
        assertThat(form.toFilter().from()).isNull();

        form.setStatus(OrderStatus.SCHEDULED);
        form.setFrom("2026-11-01");
        form.setTo("2026-11-30");
        form.setPatientId(" PAT-1 ");
        form.setModality(ModalityType.MRI);
        form.setPriority(PriorityLevel.STAT_URGENT);
        assertThat(form.validate()).isEmpty();
        assertThat(form.toFilter()).satisfies(f -> {
            assertThat(f.from()).isEqualTo(LocalDate.of(2026, 11, 1));
            assertThat(f.to()).isEqualTo(LocalDate.of(2026, 11, 30));
            assertThat(f.patientId()).isEqualTo("PAT-1");
            assertThat(f.status()).isEqualTo(OrderStatus.SCHEDULED);
            assertThat(f.modality()).isEqualTo(ModalityType.MRI);
            assertThat(f.priority()).isEqualTo(PriorityLevel.STAT_URGENT);
        });
    }

    @Test
    void filterRejectsBadDatesAndAnInvertedRange() {
        OrderFilterForm form = new OrderFilterForm();
        form.setFrom("01/11/2026");
        assertThat(form.validate()).containsOnlyKeys("from");

        form.setFrom("2026-11-30");
        form.setTo("2026-11-01");
        assertThat(form.validate()).containsOnlyKeys("to");
    }

    @Test
    void modificationNeedsAReasonAndARealChange() {
        OrderChangeForm form = OrderChangeForm.of(ORDER);
        assertThat(form.getExpectedVersion()).isEqualTo(3);
        assertThat(form.validateModification(ORDER)).containsOnlyKeys("reason");

        form.setReason("patient worse");
        assertThat(form.validateModification(ORDER)).containsOnlyKeys("priority");

        form.setClinicalIndication("x".repeat(OrderChangeForm.MAX_TEXT_LENGTH + 1));
        form.setClinicalJustification("y".repeat(OrderChangeForm.MAX_TEXT_LENGTH + 1));
        assertThat(form.validateModification(ORDER)).containsOnlyKeys("clinicalIndication", "clinicalJustification");

        form.setReason("r".repeat(OrderChangeForm.MAX_TEXT_LENGTH + 1));
        assertThat(form.validateModification(null)).containsKey("reason");
    }

    @Test
    void modificationSendsOnlyWhatChanged() {
        OrderChangeForm form = OrderChangeForm.of(ORDER);
        form.setPriority(PriorityLevel.STAT_URGENT);
        form.setClinicalIndication(" headache ");
        form.setClinicalJustification("new finding");
        form.setReason(" patient worse ");
        assertThat(form.validateModification(ORDER)).isEmpty();

        OrderTrackingApiClient.UpdatePayload payload = form.toUpdatePayload(ORDER);
        assertThat(payload).isEqualTo(new OrderTrackingApiClient.UpdatePayload(3, "STAT_URGENT", null, "new finding",
                "patient worse"));

        OrderChangeForm sameAsBefore = OrderChangeForm.of(ORDER);
        sameAsBefore.setReason("r");
        sameAsBefore.setClinicalJustification("other");
        assertThat(sameAsBefore.toUpdatePayload(ORDER).priority()).isNull();

        OrderChangeForm noCurrent = new OrderChangeForm();
        noCurrent.setPriority(PriorityLevel.ROUTINE);
        noCurrent.setClinicalIndication("i");
        noCurrent.setReason("r");
        assertThat(noCurrent.toUpdatePayload(null)).isEqualTo(new OrderTrackingApiClient.UpdatePayload(-1,
                "ROUTINE", "i", null, "r"));
    }

    @Test
    void cancellationNeedsARationale() {
        OrderChangeForm form = OrderChangeForm.of(ORDER);
        assertThat(form.validateCancellation()).containsOnlyKeys("reason");
        form.setReason("  ");
        assertThat(form.validateCancellation()).containsOnlyKeys("reason");
        form.setReason(" no longer needed ");
        assertThat(form.validateCancellation()).isEmpty();
        assertThat(form.toCancelPayload()).isEqualTo(new OrderTrackingApiClient.CancelPayload(3, "no longer needed"));
    }

    @Test
    void scheduleQueryDefaultsToOneWeekAndAllowsAtMostFourteenDays() {
        LocalDate today = LocalDate.of(2026, 12, 2);
        ScheduleQueryForm form = new ScheduleQueryForm();
        form.applyDefaults(today);
        assertThat(form.getFrom()).isEqualTo("2026-12-02");
        assertThat(form.getTo()).isEqualTo("2026-12-08");
        assertThat(form.validate()).isEmpty();
        assertThat(form.toQuery().modality()).isNull();

        form.setTo("2026-12-15");
        assertThat(form.validate()).isEmpty();
        form.setTo("2026-12-16");
        assertThat(form.validate()).containsOnlyKeys("to");
        form.setTo("2026-12-01");
        assertThat(form.validate()).containsOnlyKeys("to");

        ScheduleQueryForm fromOnly = new ScheduleQueryForm();
        fromOnly.setFrom("2026-12-10");
        fromOnly.setModality(" MRI ");
        fromOnly.setLocationId(" LOC-1 ");
        fromOnly.applyDefaults(today);
        assertThat(fromOnly.getTo()).isEqualTo("2026-12-16");
        assertThat(fromOnly.toQuery().modality()).isEqualTo("MRI");
        assertThat(fromOnly.toQuery().locationId()).isEqualTo("LOC-1");

        ScheduleQueryForm badFrom = new ScheduleQueryForm();
        badFrom.setFrom("tomorrow");
        badFrom.applyDefaults(today);
        assertThat(badFrom.getTo()).isEqualTo("2026-12-08");
        assertThat(badFrom.validate()).containsOnlyKeys("from");
    }
}
