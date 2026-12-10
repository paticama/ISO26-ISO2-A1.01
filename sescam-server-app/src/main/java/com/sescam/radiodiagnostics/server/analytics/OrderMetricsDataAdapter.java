package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.analytics.FollowUpSnapshotDTO;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsSnapshotDTO;
import com.sescam.radiodiagnostics.common.orders.AssignedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpOccurrenceDTO;
import com.sescam.radiodiagnostics.common.orders.OrderHistoryEntryDTO;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Read-only server adapter implementing C10's {@link OrderMetricsDataGateway} for UC-PHY-06 over C4 (orders and
 * surveillance plans) and C5 (bookings). It only reads the public DTOs of the domain objects and never changes them.
 *
 * <p>Milestones come from the order tracking history (UC-PHY-03): first {@code EXECUTED} and first {@code REPORTED}
 * event. Room and location come from the active booking of the order.
 */
public class OrderMetricsDataAdapter implements OrderMetricsDataGateway {

    private final OrderRepository orderRepository;
    private final SurveillancePlanRepository planRepository;
    private final BookingRepository bookingRepository;

    public OrderMetricsDataAdapter(OrderRepository orderRepository,
                                   SurveillancePlanRepository planRepository,
                                   BookingRepository bookingRepository) {
        this.orderRepository = Objects.requireNonNull(orderRepository, "orderRepository must not be null");
        this.planRepository = Objects.requireNonNull(planRepository, "planRepository must not be null");
        this.bookingRepository = Objects.requireNonNull(bookingRepository, "bookingRepository must not be null");
    }

    @Override
    public List<OrderMetricsSnapshotDTO> readOrdersOf(String physicianId) {
        List<OrderMetricsSnapshotDTO> result = new ArrayList<>();
        for (DiagnosticOrder order : orderRepository.findByOrderedBy(physicianId)) {
            OrderTrackingDTO tracking = order.toTrackingDTO();
            OrderResponseDTO o = tracking.order();
            AssignedAppointmentDTO appointment = tracking.appointment();
            Optional<Booking> booking = appointment == null || appointment.bookingId() == null
                    ? Optional.empty() : bookingRepository.findById(appointment.bookingId());
            result.add(new OrderMetricsSnapshotDTO(
                    o.orderId(), o.examTypeCode(), o.modality(), o.priority(), o.status(), o.orderedAt(),
                    firstEvent(tracking.history(), "EXECUTED"),
                    firstEvent(tracking.history(), "REPORTED"),
                    appointment == null ? null : appointment.scheduledStart(),
                    booking.map(Booking::getResourceId).orElse(null),
                    booking.map(Booking::getLocationId).orElse(null)));
        }
        return result;
    }

    /**
     * Follow-ups of the physician's plans. C5 can only book orders that C4 created through UC-PHY-01, and no order
     * keeps a reference to the plan and follow-up it fulfils, so no booking can be linked to a follow-up yet: the
     * booking dates are left empty and {@link #followUpBookingsTracked()} is {@code false}.
     */
    @Override
    public List<FollowUpSnapshotDTO> readFollowUpsOf(String physicianId) {
        List<FollowUpSnapshotDTO> result = new ArrayList<>();
        for (SurveillancePlan plan : planRepository.findByOrderedBy(physicianId)) {
            SurveillancePlanDTO p = plan.toDTO();
            for (FollowUpOccurrenceDTO f : p.followUps()) {
                result.add(new FollowUpSnapshotDTO(p.planId(), f.sequence(), p.examTypeCode(), p.modality(),
                        p.priority(), f.dueDate(), f.status(), List.of()));
            }
        }
        return result;
    }

    /** {@code false} until C4 and C5 agree how a due follow-up becomes a bookable order that keeps its plan. */
    @Override
    public boolean followUpBookingsTracked() {
        return false;
    }

    private static Instant firstEvent(List<OrderHistoryEntryDTO> history, String event) {
        return history.stream()
                .filter(h -> event.equals(h.event()))
                .map(OrderHistoryEntryDTO::at)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

}
