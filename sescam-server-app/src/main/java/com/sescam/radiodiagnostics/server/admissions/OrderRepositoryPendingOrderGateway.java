package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.PendingExamRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Adapter of C5's {@link PendingOrderGateway} backed by C4's {@link OrderRepository} and queued periodic
 * surveillance follow-ups from {@link FollowUpSchedulingQueue}.
 *
 * <p>Exposes only orders in {@link OrderStatus#PENDING_SCHEDULING} or {@link OrderStatus#INCOMPLETE_INCIDENT}
 * (aborted procedures awaiting rescheduling), plus the next unbooked occurrence of each surveillance plan queued
 * through C4's {@code SurveillanceEventPublisher}, through {@link #listPendingOrders()} and
 * {@link #findByOrderId(String)}, preventing already-scheduled, reported, or cancelled orders from being booked
 * again. Read-only metadata for existing bookings (including booked follow-ups) is available through
 * {@link #findOrderDetailsById(String)}.
 */
public class OrderRepositoryPendingOrderGateway implements PendingOrderGateway {

    private final OrderRepository orderRepository;
    private final FollowUpSchedulingQueue followUpQueue;

    // In-memory state, like the rest of the stand-in repositories in this server build.
    private final Set<String> bookedOrderIds = ConcurrentHashMap.newKeySet();
    private final Map<String, PriorityLevel> priorityOverrides = new ConcurrentHashMap<>();

    public OrderRepositoryPendingOrderGateway(OrderRepository orderRepository) {
        this(orderRepository, null);
    }

    public OrderRepositoryPendingOrderGateway(OrderRepository orderRepository,
                                              FollowUpSchedulingQueue followUpQueue) {
        this.orderRepository = Objects.requireNonNull(orderRepository, "orderRepository must not be null");
        this.followUpQueue = followUpQueue;
    }

    @Override
    public List<PendingExamRequestDTO> listPendingOrders() {
        List<PendingExamRequestDTO> pending = new ArrayList<>();
        orderRepository.findAll().stream()
                .filter(this::isAwaitingScheduling)
                .filter(order -> !bookedOrderIds.contains(order.getId()))
                .map(this::toPendingRequest)
                .forEach(pending::add);
        if (followUpQueue != null) {
            followUpQueue.findNextPendingPerPlan(bookedOrderIds::contains).stream()
                    .map(this::toPendingRequest)
                    .forEach(pending::add);
        }
        return pending;
    }

    @Override
    public Optional<PendingExamRequestDTO> findByOrderId(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            return Optional.empty();
        }
        String trimmed = orderId.trim();
        Optional<PendingExamRequestDTO> order = orderRepository.findById(trimmed)
                .filter(this::isAwaitingScheduling)
                .map(this::toPendingRequest);
        if (order.isPresent() || followUpQueue == null) {
            return order;
        }
        return followUpQueue.findByRequestId(trimmed)
                .filter(entry -> !bookedOrderIds.contains(entry.requestId()))
                .map(this::toPendingRequest);
    }

    @Override
    public Optional<PendingExamRequestDTO> findOrderDetailsById(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            return Optional.empty();
        }
        String trimmed = orderId.trim();
        Optional<PendingExamRequestDTO> order = orderRepository.findById(trimmed).map(this::toPendingRequest);
        if (order.isPresent() || followUpQueue == null) {
            return order;
        }
        return followUpQueue.findByRequestId(trimmed).map(this::toPendingRequest);
    }

    @Override
    public void markOrderBooked(String orderId) {
        if (orderId != null && !orderId.isBlank()) {
            bookedOrderIds.add(orderId.trim());
        }
    }

    @Override
    public void markOrderPending(String orderId) {
        if (orderId != null && !orderId.isBlank()) {
            bookedOrderIds.remove(orderId.trim());
        }
    }

    @Override
    public void transferToBooking(String orderId, PriorityLevel priority) {
        if (orderId == null || orderId.isBlank() || priority == null) {
            return;
        }
        priorityOverrides.put(orderId.trim(), priority);
    }

    private boolean isAwaitingScheduling(DiagnosticOrder order) {
        OrderStatus status = order.getStatus();
        return status == OrderStatus.PENDING_SCHEDULING || status == OrderStatus.INCOMPLETE_INCIDENT;
    }

    private PendingExamRequestDTO toPendingRequest(DiagnosticOrder order) {
        OrderResponseDTO dto = order.toDTO();
        PriorityLevel effectivePriority = priorityOverrides.getOrDefault(order.getId(), order.getPriority());
        String modality = order.getModality() != null ? order.getModality().name() : null;
        return new PendingExamRequestDTO(
                order.getId(),
                order.getOrderNumber(),
                order.getPatientId(),
                order.getExamTypeCode(),
                dto.examTypeName(),
                modality,
                effectivePriority,
                order.getOrderedAt()
        );
    }

    private PendingExamRequestDTO toPendingRequest(FollowUpSchedulingQueue.QueuedFollowUp followUp) {
        PriorityLevel effectivePriority = priorityOverrides.getOrDefault(followUp.requestId(), followUp.priority());
        return new PendingExamRequestDTO(
                followUp.requestId(),
                followUp.requestNumber(),
                followUp.patientId(),
                followUp.examTypeCode(),
                followUp.examTypeName(),
                followUp.modality(),
                effectivePriority,
                followUp.orderedAt()
        );
    }
}
