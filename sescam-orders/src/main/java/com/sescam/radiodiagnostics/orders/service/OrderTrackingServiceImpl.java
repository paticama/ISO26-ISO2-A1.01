package com.sescam.radiodiagnostics.orders.service;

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
import com.sescam.radiodiagnostics.common.orders.OrderStatusSync;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingService;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedOrderAccessException;
import com.sescam.radiodiagnostics.common.orders.UpdateOrderRequestDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleSearchCriteriaDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import com.sescam.radiodiagnostics.common.schedules.ScheduleSummaryDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * Realization of UC-PHY-03: Manage Orders and Consult Clinical Execution Schedules, and of the status
 * synchronization with admissions (C5) and diagnostics (C7).
 */
public class OrderTrackingServiceImpl implements OrderTrackingService, OrderStatusSync {

    private final OrderRepository orderRepository;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final OrderBookingGateway bookingGateway;
    private final ScheduleService scheduleService;
    private final Clock clock;

    public OrderTrackingServiceImpl(OrderRepository orderRepository,
                                    AccessControlService accessControlService,
                                    AuditService auditService,
                                    OrderBookingGateway bookingGateway,
                                    ScheduleService scheduleService) {
        this(orderRepository, accessControlService, auditService, bookingGateway, scheduleService, Clock.systemUTC());
    }

    public OrderTrackingServiceImpl(OrderRepository orderRepository,
                                    AccessControlService accessControlService,
                                    AuditService auditService,
                                    OrderBookingGateway bookingGateway,
                                    ScheduleService scheduleService,
                                    Clock clock) {
        this.orderRepository = Objects.requireNonNull(orderRepository, "orderRepository must not be null");
        this.accessControlService = Objects.requireNonNull(accessControlService, "accessControlService must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.bookingGateway = Objects.requireNonNull(bookingGateway, "bookingGateway must not be null");
        this.scheduleService = Objects.requireNonNull(scheduleService, "scheduleService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    // --- UC-PHY-03 -------------------------------------------------------------------------------------------

    @Override
    public List<OrderResponseDTO> listMyOrders(OrderFilterDTO filter, String actorId, String actorRole) {
        checkRole(actorId, actorRole, null);
        OrderFilterDTO f = filter == null ? OrderFilterDTO.none() : filter;
        if (f.from() != null && f.to() != null && f.from().isAfter(f.to())) {
            throw new InvalidOrderDataException("'from' must not be after 'to'.", List.of("from", "to"));
        }
        List<OrderResponseDTO> orders = orderRepository.findByOrderedBy(actorId).stream()
                .filter(matches(f))
                .sorted(Comparator.comparing(DiagnosticOrder::getOrderedAt).reversed())
                .map(DiagnosticOrder::toDTO)
                .toList();
        audit("ORDERS_TRACKING_VIEWED", actorId, "orders:" + actorId, orders.size() + " orders, filter " + f);
        return orders;
    }

    @Override
    public OrderTrackingDTO getOrderTracking(String orderId, String actorId, String actorRole) {
        checkRole(actorId, actorRole, orderId);
        DiagnosticOrder order = ownOrder(orderId, actorId);
        audit("ORDER_TRACKING_VIEWED", actorId, order.getId(), "Patient " + order.getPatientId());
        return order.toTrackingDTO();
    }

    @Override
    public OrderTrackingDTO updatePendingOrder(UpdateOrderRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        checkRole(request.actorId(), request.actorRole(), request.orderId());
        if (isBlank(request.reason())) {
            auditRefusal("ORDER_MODIFICATION_REJECTED", request.actorId(), request.orderId(), "Missing reason");
            throw new InvalidOrderDataException("A reason is mandatory to modify an order.", List.of("reason"));
        }
        DiagnosticOrder order = ownOrder(request.orderId(), request.actorId());
        checkChangeable(order, request.expectedVersion(), request.actorId(), "ORDER_MODIFICATION_REJECTED");

        List<String> changes = order.changesFor(request.priority(), request.clinicalIndication(),
                request.clinicalJustification());
        if (changes.isEmpty()) {
            auditRefusal("ORDER_MODIFICATION_REJECTED", request.actorId(), order.getId(), "Nothing to change");
            throw new InvalidOrderDataException("The request does not change the order.",
                    List.of("priority", "clinicalIndication", "clinicalJustification"));
        }
        String reason = request.reason().trim();
        // Audit before changing anything (NFR-11): if the audit store fails, the order stays as it was.
        auditChange("ORDER_MODIFIED", request.actorId(), order, describe(order),
                describe(order.getStatus(), request.priority() == null ? order.getPriority() : request.priority(),
                        isBlank(request.clinicalIndication()) ? order.getClinicalIndication()
                                : request.clinicalIndication().trim(),
                        isBlank(request.clinicalJustification()) ? order.getClinicalJustification()
                                : request.clinicalJustification().trim()),
                String.join(", ", changes) + ". Reason: " + reason);
        order.modify(request.priority(), request.clinicalIndication(), request.clinicalJustification(), reason,
                request.actorId(), clock.instant());
        orderRepository.save(order);
        return order.toTrackingDTO();
    }

    @Override
    public OrderTrackingDTO cancelOrder(CancelOrderRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        checkRole(request.actorId(), request.actorRole(), request.orderId());
        if (isBlank(request.reason())) {
            auditRefusal("ORDER_CANCELLATION_REJECTED", request.actorId(), request.orderId(), "Missing reason");
            throw new InvalidOrderDataException("A cancellation rationale is mandatory.", List.of("reason"));
        }
        DiagnosticOrder order = ownOrder(request.orderId(), request.actorId());
        checkChangeable(order, request.expectedVersion(), request.actorId(), "ORDER_CANCELLATION_REJECTED");

        String reason = request.reason().trim();
        String before = describe(order);
        // Immutable audit record first (extension: Mandatory Order Cancellation Audit, NFR-11).
        auditChange("ORDER_CANCELLED", request.actorId(), order, before, "status=CANCELLED", "Reason: " + reason);

        if (order.getAppointment() != null) {
            String bookingId = order.getAppointment().bookingId();
            try {
                bookingGateway.releaseAppointment(order.getId(), bookingId, "Order cancelled by physician: " + reason);
            } catch (RuntimeException ex) {
                auditRefusal("ORDER_CANCELLATION_FAILED", request.actorId(), order.getId(),
                        "Booking " + bookingId + " was not released: " + ex.getMessage());
                if (ex instanceof AppointmentReleaseException release) {
                    throw release;
                }
                throw new AppointmentReleaseException("The appointment could not be released. The order is not "
                        + "cancelled. Please retry.", ex);
            }
        }
        order.cancel(reason, request.actorId(), clock.instant());
        orderRepository.save(order);
        return order.toTrackingDTO();
    }

    @Override
    public List<ExecutionScheduleDTO> consultExecutionSchedules(ExecutionScheduleQueryDTO query, String actorId,
                                                                String actorRole) {
        checkRole(actorId, actorRole, null);
        if (query == null || query.from() == null || query.to() == null || query.from().isAfter(query.to())
                || ChronoUnit.DAYS.between(query.from(), query.to()) >= ExecutionScheduleQueryDTO.MAX_DAYS) {
            throw new InvalidOrderDataException("Give a date range 'from'-'to' of at most "
                    + ExecutionScheduleQueryDTO.MAX_DAYS + " days.", List.of("from", "to"));
        }
        String modality = isBlank(query.modality()) ? null : query.modality().trim().toUpperCase(Locale.ROOT);
        String location = isBlank(query.locationId()) ? null : query.locationId().trim();
        List<ExecutionScheduleDTO> result = new ArrayList<>();
        for (LocalDate day = query.from(); !day.isAfter(query.to()); day = day.plusDays(1)) {
            for (ScheduleSummaryDTO s : scheduleService.searchSchedules(
                    new ScheduleSearchCriteriaDTO(day, null, location, null), actorId, actorRole)) {
                if (modality == null || modality.equalsIgnoreCase(s.modality())) {
                    result.add(new ExecutionScheduleDTO(day, s.scheduleId(), s.resourceId(), s.locationId(),
                            s.modality(), s.start(), s.end(), s.status() == null ? null : s.status().name(),
                            s.totalCapacity(), s.bookedCount(), Math.max(0, s.totalCapacity() - s.bookedCount())));
                }
            }
        }
        result.sort(Comparator.comparing(ExecutionScheduleDTO::start).thenComparing(ExecutionScheduleDTO::resourceId));
        return result;
    }

    // --- Status synchronization (events of C5 and C7) ----------------------------------------------------------

    @Override
    public void onAppointmentAssigned(String orderId, String bookingId, String slotId, LocalDateTime scheduledStart,
                                      Instant occurredAt) {
        apply(orderId, o -> o.assignAppointment(bookingId, slotId, scheduledStart, at(occurredAt)));
    }

    @Override
    public void onAppointmentReleased(String orderId, String bookingId, Instant occurredAt) {
        apply(orderId, o -> o.releaseAppointment(bookingId, at(occurredAt)));
    }

    @Override
    public void onProcedureExecuted(String orderId, boolean completed, String detail, Instant occurredAt) {
        apply(orderId, o -> o.recordExecution(completed, detail, at(occurredAt)));
    }

    @Override
    public void onReportAvailable(String orderId, Instant occurredAt) {
        apply(orderId, o -> o.recordReport(at(occurredAt)));
    }

    private void apply(String orderId, Predicate<DiagnosticOrder> change) {
        orderRepository.findById(orderId).ifPresent(order -> {
            if (change.test(order)) {
                orderRepository.save(order);
            }
        });
    }

    private Instant at(Instant occurredAt) {
        return occurredAt == null ? clock.instant() : occurredAt;
    }

    // --- helpers ------------------------------------------------------------------------------------------------

    private static Predicate<DiagnosticOrder> matches(OrderFilterDTO f) {
        return o -> (f.status() == null || o.getStatus() == f.status())
                && (f.priority() == null || o.getPriority() == f.priority())
                && (f.modality() == null || o.getModality() == f.modality())
                && (isBlank(f.patientId()) || o.getPatientId().equalsIgnoreCase(f.patientId().trim()))
                && (f.from() == null || !day(o).isBefore(f.from()))
                && (f.to() == null || !day(o).isAfter(f.to()));
    }

    private static LocalDate day(DiagnosticOrder order) {
        return LocalDate.ofInstant(order.getOrderedAt(), ZoneOffset.UTC);
    }

    private DiagnosticOrder ownOrder(String orderId, String actorId) {
        return orderRepository.findById(orderId)
                .filter(o -> o.getOrderedBy().equals(actorId))
                .orElseThrow(() -> {
                    auditRefusal("ORDER_NOT_FOUND", actorId, orderId, "Unknown order or another physician's");
                    return new OrderNotFoundException("Order '" + orderId + "' not found.");
                });
    }

    private void checkChangeable(DiagnosticOrder order, long expectedVersion, String actorId, String refusal) {
        if (!order.isModifiable()) {
            auditRefusal(refusal, actorId, order.getId(), "Order is " + order.getStatus());
            throw new OrderNotModifiableException("Order " + order.getOrderNumber() + " is " + order.getStatus()
                    + " and can no longer be modified or cancelled.", order.getStatus());
        }
        if (order.getVersion() != expectedVersion) {
            auditRefusal(refusal, actorId, order.getId(), "Stale version " + expectedVersion);
            throw new ConcurrentOrderChangeException("Order " + order.getOrderNumber()
                    + " changed since you opened it. Reload it and try again.");
        }
    }

    private static String describe(DiagnosticOrder order) {
        return describe(order.getStatus(), order.getPriority(), order.getClinicalIndication(),
                order.getClinicalJustification());
    }

    private static String describe(Object status, Object priority, String indication, String justification) {
        return "status=" + status + ", priority=" + priority + ", indication=" + indication
                + ", justification=" + justification;
    }

    private void checkRole(String actorId, String actorRole, String resourceKey) {
        if (isBlank(actorId) || !accessControlService.canOrderProcedures(actorId, actorRole)) {
            auditRefusal("ORDER_ACCESS_DENIED", actorId, resourceKey, "Role: " + actorRole);
            throw new UnauthorizedOrderAccessException("Role '" + actorRole + "' may not manage diagnostic orders.");
        }
    }

    private void audit(String action, String actorId, String resourceKey, String details) {
        auditService.recordEvent(new AuditEventDTO(action, isBlank(actorId) ? "UNKNOWN" : actorId, resourceKey,
                null, null, details, clock.instant()));
    }

    private void auditChange(String action, String actorId, DiagnosticOrder order, String before, String after,
                             String details) {
        auditService.recordEvent(new AuditEventDTO(action, actorId, order.getId(), before, after,
                "Order " + order.getOrderNumber() + ". " + details, clock.instant()));
    }

    /** Best-effort audit of a refusal: a failing audit store must not hide the clear answer. */
    private void auditRefusal(String action, String actorId, String resourceKey, String details) {
        try {
            audit(action, actorId, resourceKey, details);
        } catch (RuntimeException ex) {
            // best effort
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
