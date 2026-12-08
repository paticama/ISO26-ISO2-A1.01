package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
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
import java.time.LocalDate;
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
 * event. Room and location come from the active booking of the order. The bookings of a surveillance plan are found
 * the same way as UC-PAT-04: a booking of the same patient whose order reference is the plan id or plan number.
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

    @Override
    public List<FollowUpSnapshotDTO> readFollowUpsOf(String physicianId) {
        List<Booking> bookings = bookingRepository.findAll();
        List<FollowUpSnapshotDTO> result = new ArrayList<>();
        for (SurveillancePlan plan : planRepository.findByOrderedBy(physicianId)) {
            SurveillancePlanDTO p = plan.toDTO();
            List<LocalDate> bookedDates = bookings.stream()
                    .filter(b -> b.isOwnedBy(p.patientId()))
                    .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                    .filter(b -> b.getScheduledStart() != null)
                    .filter(b -> belongsToPlan(b.getOrderId(), p.planId(), p.planNumber()))
                    .map(b -> b.getScheduledStart().toLocalDate())
                    .sorted()
                    .toList();
            for (FollowUpOccurrenceDTO f : p.followUps()) {
                result.add(new FollowUpSnapshotDTO(p.planId(), f.sequence(), p.examTypeCode(), p.modality(),
                        p.priority(), f.dueDate(), f.status(), bookedDates));
            }
        }
        return result;
    }

    private static Instant firstEvent(List<OrderHistoryEntryDTO> history, String event) {
        return history.stream()
                .filter(h -> event.equals(h.event()))
                .map(OrderHistoryEntryDTO::at)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    /** Same rule as the UC-PAT-04 follow-up lookup: the booking's order reference is the plan id or number. */
    static boolean belongsToPlan(String orderRef, String planId, String planNumber) {
        if (orderRef == null) {
            return false;
        }
        return orderRef.equals(planId) || orderRef.equals(planNumber)
                || (planId != null && orderRef.startsWith(planId + "-"))
                || (planNumber != null && orderRef.startsWith(planNumber + "-"));
    }
}
