package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.orders.FollowUpBookingLookupGateway;
import com.sescam.radiodiagnostics.common.orders.LinkedAppointmentDTO;
import com.sescam.radiodiagnostics.server.admissions.FollowUpSchedulingQueue;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Server adapter implementing C4's {@link FollowUpBookingLookupGateway} over C5's {@link BookingRepository}
 * using the explicit plan-to-request links registered by {@link FollowUpSchedulingQueue} (UC-PAT-04 A2).
 *
 * <p>Cancelled bookings are ignored so a cancelled appointment never appears as active. Active bookings
 * ({@code BOOKED}, {@code CONFIRMED}, {@code RESCHEDULED}) take precedence over {@code EXECUTED} ones; an
 * {@code EXECUTED} booking is returned only when every queued occurrence of the plan has been executed, so a
 * multi-occurrence plan is not prematurely reported as {@code COMPLETED}.
 */
public class BookingRepositoryFollowUpLookupGateway implements FollowUpBookingLookupGateway {

    private final BookingRepository bookingRepository;
    private final FollowUpSchedulingQueue followUpQueue;

    public BookingRepositoryFollowUpLookupGateway(BookingRepository bookingRepository,
                                                  FollowUpSchedulingQueue followUpQueue) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository, "bookingRepository must not be null");
        this.followUpQueue = Objects.requireNonNull(followUpQueue, "followUpQueue must not be null");
    }

    @Override
    public Optional<LinkedAppointmentDTO> findBookingForFollowUp(String patientId, String planId, String planNumber) {
        if (isBlank(patientId) || isBlank(planId)) {
            return Optional.empty();
        }
        List<FollowUpSchedulingQueue.QueuedFollowUp> planFollowUps = followUpQueue.findByPlanId(planId);
        if (planFollowUps.isEmpty()) {
            return Optional.empty();
        }
        Set<String> requestIds = planFollowUps.stream()
                .map(FollowUpSchedulingQueue.QueuedFollowUp::requestId)
                .collect(Collectors.toSet());

        List<Booking> matching = bookingRepository.findAll().stream()
                .filter(booking -> booking.isOwnedBy(patientId))
                .filter(booking -> requestIds.contains(booking.getOrderId()))
                .filter(booking -> booking.getStatus() != BookingStatus.CANCELLED)
                .toList();
        if (matching.isEmpty()) {
            return Optional.empty();
        }

        Optional<Booking> active = matching.stream()
                .filter(booking -> !booking.isFinal())
                .min(Comparator.comparing(Booking::getScheduledStart, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Booking::getBookingId));
        if (active.isPresent()) {
            return active.map(BookingRepositoryFollowUpLookupGateway::toLinkedAppointment);
        }

        List<Booking> executed = matching.stream()
                .filter(booking -> booking.getStatus() == BookingStatus.EXECUTED)
                .toList();
        Set<String> executedOrderIds = executed.stream()
                .map(Booking::getOrderId)
                .collect(Collectors.toSet());
        if (executedOrderIds.containsAll(requestIds)) {
            return executed.stream()
                    .max(Comparator.comparing(Booking::getScheduledStart,
                                    Comparator.nullsFirst(Comparator.naturalOrder()))
                            .thenComparing(Booking::getBookingId))
                    .map(BookingRepositoryFollowUpLookupGateway::toLinkedAppointment);
        }
        return Optional.empty();
    }

    private static LinkedAppointmentDTO toLinkedAppointment(Booking booking) {
        return new LinkedAppointmentDTO(
                booking.getBookingId(),
                booking.getScheduledStart(),
                booking.getLocationId(),
                booking.getResourceId(),
                booking.getStatus()
        );
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
