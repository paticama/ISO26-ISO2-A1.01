package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.PendingExamRequestDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.FollowUpQueuedEvent;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.internal.InMemoryExamTypeService;
import com.sescam.radiodiagnostics.orders.repository.InMemoryOrderRepository;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class OrderRepositoryPendingOrderGatewayTest {

    private static final Instant AT = Instant.parse("2026-12-03T09:00:00Z");

    private InMemoryOrderRepository orderRepository;
    private OrderRepositoryPendingOrderGateway gateway;

    @BeforeEach
    void setUp() {
        orderRepository = new InMemoryOrderRepository();
        gateway = new OrderRepositoryPendingOrderGateway(orderRepository);
    }

    private DiagnosticOrder order(String id, ModalityType modality) {
        return new DiagnosticOrder(id, "PHY-2026-" + id, "PAT-1", "CT-ABD-C", "Abdominal CT",
                modality, "Pain", "Rule out lesion", PriorityLevel.ROUTINE,
                false, null, null, "dr-1", AT);
    }

    @Test
    void findByOrderIdFiltersOutReportedCancelledAndScheduledOrders() {
        DiagnosticOrder pending = order("ORD-PENDING", ModalityType.CT);
        DiagnosticOrder incomplete = order("ORD-INCOMPLETE", ModalityType.CT);
        incomplete.recordExecution(false, "Contrast reaction", AT.plusSeconds(60));

        DiagnosticOrder scheduled = order("ORD-SCHEDULED", ModalityType.CT);
        scheduled.assignAppointment("BKG-1", "SL-1", LocalDateTime.of(2026, 12, 5, 9, 0), AT.plusSeconds(60));

        DiagnosticOrder reported = order("ORD-REPORTED", ModalityType.CT);
        reported.recordExecution(true, null, AT.plusSeconds(60));
        reported.recordReport(AT.plusSeconds(120));

        DiagnosticOrder cancelled = order("ORD-CANCELLED", ModalityType.CT);
        cancelled.cancel("No longer needed", "dr-1", AT.plusSeconds(60));

        orderRepository.save(pending);
        orderRepository.save(incomplete);
        orderRepository.save(scheduled);
        orderRepository.save(reported);
        orderRepository.save(cancelled);

        assertThat(gateway.findByOrderId("ORD-PENDING")).isPresent();
        assertThat(gateway.findByOrderId("ORD-INCOMPLETE")).isPresent();
        assertThat(gateway.findByOrderId("ORD-SCHEDULED")).isEmpty();
        assertThat(gateway.findByOrderId("ORD-REPORTED")).isEmpty();
        assertThat(gateway.findByOrderId("ORD-CANCELLED")).isEmpty();
        assertThat(gateway.findByOrderId("ORD-UNKNOWN")).isEmpty();
        assertThat(gateway.findByOrderId("   ")).isEmpty();

        // Read-only metadata lookup still finds scheduled/reported orders for appointment details
        assertThat(gateway.findOrderDetailsById("ORD-SCHEDULED")).isPresent();
        assertThat(gateway.findOrderDetailsById("ORD-REPORTED")).isPresent();
    }

    @Test
    void preservesTransferToBookingPriorityAndHandlesNullModality() {
        DiagnosticOrder noModality = order("ORD-NOMOD", null);
        orderRepository.save(noModality);

        gateway.transferToBooking("ORD-NOMOD", PriorityLevel.STAT_URGENT);

        PendingExamRequestDTO found = gateway.findByOrderId("ORD-NOMOD").orElseThrow();
        assertThat(found.priority()).isEqualTo(PriorityLevel.STAT_URGENT);
        assertThat(found.modality()).isNull();
    }

    @Test
    void exposesQueuedFollowUpsSequentiallyAndPreservesMetadataAfterBooking() {
        FollowUpSchedulingQueue queue = new FollowUpSchedulingQueue(
                new InMemorySurveillancePlanRepository(), new InMemoryExamTypeService());
        OrderRepositoryPendingOrderGateway withFollowUps = new OrderRepositoryPendingOrderGateway(orderRepository, queue);

        queue.enqueue(new FollowUpQueuedEvent("SVP-10", "SVP-2026-10", 1, "PAT-1", "XR-CHEST",
                PriorityLevel.ROUTINE, false, LocalDate.of(2027, 6, 1), AT));
        queue.enqueue(new FollowUpQueuedEvent("SVP-10", "SVP-2026-10", 2, "PAT-1", "XR-CHEST",
                PriorityLevel.ROUTINE, false, LocalDate.of(2027, 12, 1), AT));

        assertThat(withFollowUps.listPendingOrders())
                .extracting(PendingExamRequestDTO::orderId)
                .containsExactly("SVP-10-F1");

        withFollowUps.transferToBooking("SVP-10-F1", PriorityLevel.PREFERENTIAL);
        PendingExamRequestDTO pendingFirst = withFollowUps.findByOrderId("SVP-10-F1").orElseThrow();
        assertThat(pendingFirst.priority()).isEqualTo(PriorityLevel.PREFERENTIAL);
        assertThat(pendingFirst.modality()).isEqualTo("X_RAY");

        withFollowUps.markOrderBooked("SVP-10-F1");
        assertThat(withFollowUps.findByOrderId("SVP-10-F1")).isEmpty();
        assertThat(withFollowUps.findOrderDetailsById("SVP-10-F1")).isPresent();
        assertThat(withFollowUps.listPendingOrders())
                .extracting(PendingExamRequestDTO::orderId)
                .containsExactly("SVP-10-F2");

        withFollowUps.markOrderPending("SVP-10-F1");
        assertThat(withFollowUps.findByOrderId("SVP-10-F1")).isPresent();
        assertThat(withFollowUps.listPendingOrders())
                .extracting(PendingExamRequestDTO::orderId)
                .containsExactly("SVP-10-F1");
    }
}
