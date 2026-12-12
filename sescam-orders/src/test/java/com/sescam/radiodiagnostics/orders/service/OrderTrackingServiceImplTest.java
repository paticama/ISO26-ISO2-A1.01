package com.sescam.radiodiagnostics.orders.service;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.AppointmentReleaseException;
import com.sescam.radiodiagnostics.common.orders.CancelOrderRequestDTO;
import com.sescam.radiodiagnostics.common.orders.ConcurrentOrderChangeException;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleDTO;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleQueryDTO;
import com.sescam.radiodiagnostics.common.orders.InvalidOrderDataException;
import com.sescam.radiodiagnostics.common.orders.OrderBookingGateway;
import com.sescam.radiodiagnostics.common.orders.OrderFilterDTO;
import com.sescam.radiodiagnostics.common.orders.OrderNotFoundException;
import com.sescam.radiodiagnostics.common.orders.OrderNotModifiableException;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedOrderAccessException;
import com.sescam.radiodiagnostics.common.orders.UpdateOrderRequestDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleSearchCriteriaDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import com.sescam.radiodiagnostics.common.schedules.ScheduleStatus;
import com.sescam.radiodiagnostics.common.schedules.ScheduleSummaryDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.internal.NoOpOrderBookingGateway;
import com.sescam.radiodiagnostics.orders.repository.InMemoryOrderRepository;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderTrackingServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final String DOCTOR = "dr-1";
    private static final String ROLE = "PHYSICIAN";
    private static final LocalDateTime SLOT = LocalDateTime.of(2026, 12, 10, 9, 30);

    private final AccessControlService accessControl = AccessControlService.standardRolesOnly();
    private OrderRepository repository;
    private AuditService auditService;
    private OrderBookingGateway bookingGateway;
    private ScheduleService scheduleService;
    private OrderTrackingServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = spy(new InMemoryOrderRepository());
        auditService = mock(AuditService.class);
        bookingGateway = mock(OrderBookingGateway.class);
        scheduleService = mock(ScheduleService.class);
        service = new OrderTrackingServiceImpl(repository, accessControl, auditService, bookingGateway,
                scheduleService, Clock.fixed(NOW, ZoneOffset.UTC));
        repository.save(order("ORD-1", DOCTOR, "PAT-1", ModalityType.X_RAY, PriorityLevel.ROUTINE, "2026-11-20T08:00:00Z"));
        repository.save(order("ORD-2", DOCTOR, "PAT-2", ModalityType.MRI, PriorityLevel.STAT_URGENT, "2026-11-28T08:00:00Z"));
        repository.save(order("ORD-3", "dr-2", "PAT-1", ModalityType.X_RAY, PriorityLevel.ROUTINE, "2026-11-29T08:00:00Z"));
    }

    private static DiagnosticOrder order(String id, String doctor, String patient, ModalityType modality,
                                         PriorityLevel priority, String at) {
        return new DiagnosticOrder(id, "PHY-2026-" + id, patient, "EXAM", "Exam", modality, "indication",
                "justification", priority, false, null, null, doctor, Instant.parse(at));
    }

    private List<AuditEventDTO> audits() {
        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(auditService, atLeastOnce()).recordEvent(captor.capture());
        return captor.getAllValues();
    }

    private List<String> auditActions() {
        return audits().stream().map(AuditEventDTO::action).toList();
    }

    // --- steps 2-3 -----------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Step 2: the physician sees only their orders, newest first, and the access is audited")
    void listsOwnOrders() {
        List<OrderResponseDTO> orders = service.listMyOrders(null, DOCTOR, ROLE);

        assertThat(orders).extracting(OrderResponseDTO::orderId).containsExactly("ORD-2", "ORD-1");
        assertThat(auditActions()).containsExactly("ORDERS_TRACKING_VIEWED");
    }

    @Test
    @DisplayName("Step 3: filters by status, dates, patient, modality and priority")
    void filters() {
        service.onAppointmentAssigned("ORD-1", "BK-1", "SL-1", SLOT, NOW);

        assertThat(ids(new OrderFilterDTO(OrderStatus.SCHEDULED, null, null, null, null, null))).containsExactly("ORD-1");
        assertThat(ids(new OrderFilterDTO(null, LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 30), null, null, null)))
                .containsExactly("ORD-2");
        assertThat(ids(new OrderFilterDTO(null, null, LocalDate.of(2026, 11, 20), null, null, null))).containsExactly("ORD-1");
        assertThat(ids(new OrderFilterDTO(null, null, null, " pat-2 ", null, null))).containsExactly("ORD-2");
        assertThat(ids(new OrderFilterDTO(null, null, null, null, ModalityType.X_RAY, null))).containsExactly("ORD-1");
        assertThat(ids(new OrderFilterDTO(null, null, null, null, null, PriorityLevel.STAT_URGENT))).containsExactly("ORD-2");
    }

    private List<String> ids(OrderFilterDTO filter) {
        return service.listMyOrders(filter, DOCTOR, ROLE).stream().map(OrderResponseDTO::orderId).toList();
    }

    @Test
    @DisplayName("Reversed date range is rejected")
    void reversedRange() {
        assertThatThrownBy(() -> service.listMyOrders(new OrderFilterDTO(null, LocalDate.of(2026, 12, 2),
                LocalDate.of(2026, 12, 1), null, null, null), DOCTOR, ROLE))
                .isInstanceOf(InvalidOrderDataException.class);
    }

    @Test
    @DisplayName("Step 3: tracking shows history and appointment; another physician's order is not found")
    void tracking() {
        service.onAppointmentAssigned("ORD-1", "BK-1", "SL-1", SLOT, NOW);

        OrderTrackingDTO tracking = service.getOrderTracking("ORD-1", DOCTOR, ROLE);
        assertThat(tracking.order().status()).isEqualTo(OrderStatus.SCHEDULED);
        assertThat(tracking.appointment().bookingId()).isEqualTo("BK-1");
        assertThat(tracking.history()).hasSize(2);
        assertThat(tracking.modifiable()).isTrue();

        assertThatThrownBy(() -> service.getOrderTracking("ORD-3", DOCTOR, ROLE)).isInstanceOf(OrderNotFoundException.class);
        assertThatThrownBy(() -> service.getOrderTracking("NOPE", DOCTOR, ROLE)).isInstanceOf(OrderNotFoundException.class);
        assertThat(auditActions()).contains("ORDER_TRACKING_VIEWED", "ORDER_NOT_FOUND");
    }

    @Test
    @DisplayName("Only physicians may manage orders; an unidentified actor is refused")
    void roles() {
        assertThatThrownBy(() -> service.listMyOrders(null, "adm-1", "ADMISSIONS_STAFF"))
                .isInstanceOf(UnauthorizedOrderAccessException.class);
        assertThatThrownBy(() -> service.getOrderTracking("ORD-1", " ", ROLE))
                .isInstanceOf(UnauthorizedOrderAccessException.class);
        assertThatThrownBy(() -> service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 1, "r", "p-1", "PATIENT")))
                .isInstanceOf(UnauthorizedOrderAccessException.class);
        assertThatThrownBy(() -> service.consultExecutionSchedules(
                new ExecutionScheduleQueryDTO(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 3), null, null),
                "t-1", "RECEPTIONIST")).isInstanceOf(UnauthorizedOrderAccessException.class);
        assertThat(auditActions()).containsOnly("ORDER_ACCESS_DENIED");
    }

    // --- 3a: modify ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("3a: a pending order is modified; the audit keeps old and new values")
    void modifies() {
        OrderTrackingDTO result = service.updatePendingOrder(new UpdateOrderRequestDTO("ORD-1", 1,
                PriorityLevel.PREFERENTIAL, "worse", null, "Symptoms worsened", DOCTOR, ROLE));

        assertThat(result.order().priority()).isEqualTo(PriorityLevel.PREFERENTIAL);
        assertThat(result.order().clinicalIndication()).isEqualTo("worse");
        assertThat(result.order().version()).isEqualTo(2L);
        AuditEventDTO audit = audits().get(0);
        assertThat(audit.action()).isEqualTo("ORDER_MODIFIED");
        assertThat(audit.previousValue()).contains("priority=ROUTINE", "indication=indication");
        assertThat(audit.newValue()).contains("priority=PREFERENTIAL", "indication=worse");
        assertThat(audit.details()).contains("Symptoms worsened");
        assertThat(repository.findById("ORD-1").orElseThrow().getPriority()).isEqualTo(PriorityLevel.PREFERENTIAL);
    }

    @Test
    @DisplayName("3a: modification needs a reason and an actual change")
    void modifyValidation() {
        assertThatThrownBy(() -> service.updatePendingOrder(new UpdateOrderRequestDTO("ORD-1", 1,
                PriorityLevel.PREFERENTIAL, null, null, " ", DOCTOR, ROLE)))
                .isInstanceOf(InvalidOrderDataException.class);
        assertThatThrownBy(() -> service.updatePendingOrder(new UpdateOrderRequestDTO("ORD-1", 1,
                PriorityLevel.ROUTINE, null, null, "r", DOCTOR, ROLE)))
                .isInstanceOf(InvalidOrderDataException.class);
        assertThat(repository.findById("ORD-1").orElseThrow().getVersion()).isEqualTo(1L);
    }

    @Test
    @DisplayName("AC1: an executed order cannot be modified or cancelled")
    void executedCannotChange() {
        service.onProcedureExecuted("ORD-1", true, null, NOW);

        assertThatThrownBy(() -> service.updatePendingOrder(new UpdateOrderRequestDTO("ORD-1", 2,
                PriorityLevel.STAT_URGENT, null, null, "r", DOCTOR, ROLE)))
                .isInstanceOfSatisfying(OrderNotModifiableException.class,
                        ex -> assertThat(ex.getStatus()).isEqualTo(OrderStatus.EXECUTED_PENDING_REPORT));
        assertThatThrownBy(() -> service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 2, "r", DOCTOR, ROLE)))
                .isInstanceOf(OrderNotModifiableException.class);
        verifyNoInteractions(bookingGateway);
        assertThat(auditActions()).containsExactly("ORDER_MODIFICATION_REJECTED", "ORDER_CANCELLATION_REJECTED");
    }

    @Test
    @DisplayName("A stale version is refused so a concurrent change is not overwritten")
    void staleVersion() {
        service.onAppointmentAssigned("ORD-1", "BK-1", "SL-1", SLOT, NOW);

        assertThatThrownBy(() -> service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 1, "r", DOCTOR, ROLE)))
                .isInstanceOf(ConcurrentOrderChangeException.class);
        verifyNoInteractions(bookingGateway);
    }

    @Test
    @DisplayName("NFR-11: if the audit store fails, the modification is not applied")
    void modifyAuditFailure() {
        doThrow(new IllegalStateException("audit down")).when(auditService).recordEvent(any());

        assertThatThrownBy(() -> service.updatePendingOrder(new UpdateOrderRequestDTO("ORD-1", 1,
                PriorityLevel.STAT_URGENT, null, null, "r", DOCTOR, ROLE))).isInstanceOf(IllegalStateException.class);
        assertThat(repository.findById("ORD-1").orElseThrow().getPriority()).isEqualTo(PriorityLevel.ROUTINE);
    }

    // --- 3a: cancel ---------------------------------------------------------------------------------------------

    @Test
    @DisplayName("AC2: cancelling a scheduled order releases its slot in admissions and logs the audit trail")
    void cancelReleasesSlot() {
        service.onAppointmentAssigned("ORD-1", "BK-1", "SL-1", SLOT, NOW);

        OrderTrackingDTO result = service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 2, " Not indicated ", DOCTOR, ROLE));

        verify(bookingGateway).releaseAppointment(eq("ORD-1"), eq("BK-1"), anyString());
        assertThat(result.order().status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(result.appointment()).isNull();
        assertThat(result.modifiable()).isFalse();
        AuditEventDTO audit = audits().get(0);
        assertThat(audit.action()).isEqualTo("ORDER_CANCELLED");
        assertThat(audit.details()).contains("Not indicated");
        assertThat(audit.previousValue()).contains("status=SCHEDULED");
    }

    @Test
    @DisplayName("Cancelling an order without appointment does not call admissions")
    void cancelWithoutAppointment() {
        assertThat(service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 1, "r", DOCTOR, ROLE)).order().status())
                .isEqualTo(OrderStatus.CANCELLED);
        verifyNoInteractions(bookingGateway);
    }

    @Test
    @DisplayName("Cancellation needs a rationale")
    void cancelNeedsReason() {
        assertThatThrownBy(() -> service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 1, null, DOCTOR, ROLE)))
                .isInstanceOfSatisfying(InvalidOrderDataException.class,
                        ex -> assertThat(ex.getInvalidFields()).containsExactly("reason"));
        assertThat(auditActions()).containsExactly("ORDER_CANCELLATION_REJECTED");
    }

    @Test
    @DisplayName("If admissions refuses to release the slot, the order is not cancelled")
    void releaseRefused() {
        service.onAppointmentAssigned("ORD-1", "BK-1", "SL-1", SLOT, NOW);
        doThrow(new AppointmentReleaseException("Inside the cancellation window", null))
                .when(bookingGateway).releaseAppointment(any(), any(), any());

        assertThatThrownBy(() -> service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 2, "r", DOCTOR, ROLE)))
                .isInstanceOf(AppointmentReleaseException.class).hasMessageContaining("window");
        assertThat(repository.findById("ORD-1").orElseThrow().getStatus()).isEqualTo(OrderStatus.SCHEDULED);
        assertThat(auditActions()).containsExactly("ORDER_CANCELLED", "ORDER_CANCELLATION_FAILED");
    }

    @Test
    @DisplayName("An unexpected admissions failure is reported as a release failure")
    void releaseCrashes() {
        service.onAppointmentAssigned("ORD-1", "BK-1", "SL-1", SLOT, NOW);
        doThrow(new IllegalStateException("boom")).when(bookingGateway).releaseAppointment(any(), any(), any());

        assertThatThrownBy(() -> service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 2, "r", DOCTOR, ROLE)))
                .isInstanceOf(AppointmentReleaseException.class).hasCauseInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("NFR-11: if the cancellation cannot be audited, nothing is released or cancelled")
    void cancelAuditFailure() {
        service.onAppointmentAssigned("ORD-1", "BK-1", "SL-1", SLOT, NOW);
        doThrow(new IllegalStateException("audit down")).when(auditService).recordEvent(any());

        assertThatThrownBy(() -> service.cancelOrder(new CancelOrderRequestDTO("ORD-1", 2, "r", DOCTOR, ROLE)))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(bookingGateway);
        assertThat(repository.findById("ORD-1").orElseThrow().getStatus()).isEqualTo(OrderStatus.SCHEDULED);
    }

    // --- steps 4-5 ----------------------------------------------------------------------------------------------

    @Test
    @DisplayName("Steps 4-5: schedules of every day in the range, filtered by modality, with free capacity")
    void schedules() {
        LocalDate d1 = LocalDate.of(2026, 12, 3);
        LocalDate d2 = d1.plusDays(1);
        when(scheduleService.searchSchedules(eq(new ScheduleSearchCriteriaDTO(d1, null, "LOC-1", null)), eq(DOCTOR), eq(ROLE)))
                .thenReturn(List.of(summary("S-MR", "MRI", d1.atTime(8, 0), 8, 3),
                        summary("S-CT", "CT", d1.atTime(9, 0), 4, 4)));
        when(scheduleService.searchSchedules(eq(new ScheduleSearchCriteriaDTO(d2, null, "LOC-1", null)), eq(DOCTOR), eq(ROLE)))
                .thenReturn(List.of(summary("S-MR2", "MRI", d2.atTime(8, 0), 8, 10)));

        List<ExecutionScheduleDTO> all = service.consultExecutionSchedules(
                new ExecutionScheduleQueryDTO(d1, d2, null, " LOC-1 "), DOCTOR, ROLE);
        assertThat(all).extracting(ExecutionScheduleDTO::scheduleId).containsExactly("S-MR", "S-CT", "S-MR2");
        assertThat(all.get(0).freeCapacity()).isEqualTo(5);
        assertThat(all.get(2).freeCapacity()).isZero();
        assertThat(all.get(0).status()).isEqualTo("OPEN");

        assertThat(service.consultExecutionSchedules(new ExecutionScheduleQueryDTO(d1, d2, "mri", "LOC-1"), DOCTOR, ROLE))
                .extracting(ExecutionScheduleDTO::scheduleId).containsExactly("S-MR", "S-MR2");
    }

    private static ScheduleSummaryDTO summary(String id, String modality, LocalDateTime start, int capacity, int booked) {
        return new ScheduleSummaryDTO(id, "ROOM-" + id, "LOC-1", modality, start, start.plusHours(4),
                ScheduleStatus.OPEN, capacity, booked);
    }

    @Test
    @DisplayName("The schedule range must be given, ordered and at most 14 days")
    void scheduleRange() {
        LocalDate d = LocalDate.of(2026, 12, 3);
        assertThatThrownBy(() -> service.consultExecutionSchedules(null, DOCTOR, ROLE))
                .isInstanceOf(InvalidOrderDataException.class);
        assertThatThrownBy(() -> service.consultExecutionSchedules(new ExecutionScheduleQueryDTO(d, null, null, null), DOCTOR, ROLE))
                .isInstanceOf(InvalidOrderDataException.class);
        assertThatThrownBy(() -> service.consultExecutionSchedules(new ExecutionScheduleQueryDTO(d, d.minusDays(1), null, null), DOCTOR, ROLE))
                .isInstanceOf(InvalidOrderDataException.class);
        assertThatThrownBy(() -> service.consultExecutionSchedules(new ExecutionScheduleQueryDTO(d, d.plusDays(14), null, null), DOCTOR, ROLE))
                .isInstanceOf(InvalidOrderDataException.class);
        when(scheduleService.searchSchedules(any(), any(), any())).thenReturn(List.of());
        assertThat(service.consultExecutionSchedules(new ExecutionScheduleQueryDTO(d, d.plusDays(13), null, null), DOCTOR, ROLE))
                .isEmpty();
    }

    // --- status synchronization ---------------------------------------------------------------------------------

    @Test
    @DisplayName("Sync: booking, release, incident, re-booking, execution and report move the order; unknown ids are ignored")
    void synchronization() {
        service.onAppointmentAssigned("ORD-1", "BK-1", "SL-1", SLOT, NOW);
        assertThat(status("ORD-1")).isEqualTo(OrderStatus.SCHEDULED);
        service.onAppointmentReleased("ORD-1", "BK-1", null);
        assertThat(status("ORD-1")).isEqualTo(OrderStatus.PENDING_SCHEDULING);
        service.onAppointmentAssigned("ORD-1", "BK-2", "SL-2", SLOT, NOW);
        service.onProcedureExecuted("ORD-1", false, "Contrast reaction", NOW);
        assertThat(status("ORD-1")).isEqualTo(OrderStatus.INCOMPLETE_INCIDENT);
        service.onAppointmentAssigned("ORD-1", "BK-3", "SL-3", SLOT.plusDays(2), NOW);
        service.onProcedureExecuted("ORD-1", true, null, NOW);
        service.onReportAvailable("ORD-1", NOW);
        assertThat(status("ORD-1")).isEqualTo(OrderStatus.REPORTED);
        service.onReportAvailable("ORD-1", NOW);

        assertThatCode(() -> {
            service.onAppointmentAssigned("UNKNOWN", "BK", "SL", SLOT, NOW);
            service.onReportAvailable(null, NOW);
        }).doesNotThrowAnyException();
        verifyNoInteractions(auditService);
    }

    private OrderStatus status(String id) {
        return repository.findById(id).orElseThrow().getStatus();
    }

    @Test
    @DisplayName("Constructor and requests reject nulls; the no-op gateway accepts releases")
    void nullChecks() {
        assertThatNullPointerException().isThrownBy(() -> new OrderTrackingServiceImpl(null, accessControl,
                auditService, bookingGateway, scheduleService));
        assertThatNullPointerException().isThrownBy(() -> service.cancelOrder(null));
        assertThatNullPointerException().isThrownBy(() -> service.updatePendingOrder(null));
        assertThatCode(() -> new NoOpOrderBookingGateway().releaseAppointment("o", "b", "r")).doesNotThrowAnyException();
        verify(repository, never()).save(org.mockito.ArgumentMatchers.argThat(o -> o.getId().equals("X")));
    }
}
