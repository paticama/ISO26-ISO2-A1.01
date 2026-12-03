package com.sescam.radiodiagnostics.server.diagnostics;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.ScheduledProcedureDTO;
import com.sescam.radiodiagnostics.common.diagnostics.ScheduledProcedureGateway;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Adapter of C7's {@link ScheduledProcedureGateway} backed by C5's {@link BookingRepository}
 * and enriched with examination metadata from C4's {@link OrderRepository}.
 */
public class BookingScheduledProcedureGateway implements ScheduledProcedureGateway {

    private final BookingRepository bookingRepository;
    private final OrderRepository orderRepository;
    private final ZoneId zone;

    public BookingScheduledProcedureGateway(BookingRepository bookingRepository, OrderRepository orderRepository) {
        this(bookingRepository, orderRepository, ZoneOffset.UTC);
    }

    public BookingScheduledProcedureGateway(BookingRepository bookingRepository,
                                            OrderRepository orderRepository,
                                            ZoneId zone) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository, "bookingRepository must not be null");
        this.orderRepository = Objects.requireNonNull(orderRepository, "orderRepository must not be null");
        this.zone = Objects.requireNonNull(zone, "zone must not be null");
    }

    @Override
    public List<ScheduledProcedureDTO> listBookedProcedures() {
        return bookingRepository.findAll().stream()
                .filter(booking -> !booking.isFinal())
                .map(this::toScheduledProcedure)
                .sorted(Comparator.comparing(ScheduledProcedureDTO::scheduledAt,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Override
    public Optional<ScheduledProcedureDTO> findByOrderId(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            return Optional.empty();
        }
        String target = orderId.trim();
        return bookingRepository.findAll().stream()
                .filter(booking -> !booking.isFinal() && target.equals(booking.getOrderId()))
                .findFirst()
                .map(this::toScheduledProcedure);
    }

    private ScheduledProcedureDTO toScheduledProcedure(Booking booking) {
        DiagnosticOrder order = orderRepository.findById(booking.getOrderId()).orElse(null);
        OrderResponseDTO orderDto = order != null ? order.toDTO() : null;

        String examTypeCode = order != null ? order.getExamTypeCode() : booking.getModality();
        String examTypeName = orderDto != null && orderDto.examTypeName() != null
                ? orderDto.examTypeName()
                : examTypeCode;
        ModalityType modality = order != null && order.getModality() != null
                ? order.getModality()
                : parseModality(booking.getModality());
        Instant scheduledAt = booking.getScheduledStart() != null
                ? booking.getScheduledStart().atZone(zone).toInstant()
                : null;
        boolean requiresContrast = order != null && order.isRequiresContrast();
        boolean requiresInformedConsent = orderDto != null
                && orderDto.consent() != null
                && orderDto.consent().informedConsentRequired();

        return new ScheduledProcedureDTO(
                booking.getOrderId(),
                booking.getPatientId(),
                examTypeCode,
                examTypeName,
                modality,
                scheduledAt,
                booking.getResourceId(),
                requiresContrast,
                requiresInformedConsent
        );
    }

    private static ModalityType parseModality(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ModalityType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
