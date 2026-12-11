package com.sescam.radiodiagnostics.server.diagnostics;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.ScheduledProcedureDTO;
import com.sescam.radiodiagnostics.common.diagnostics.ScheduledProcedureGateway;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import com.sescam.radiodiagnostics.server.admissions.FollowUpSchedulingQueue;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Adapter of C7's {@link ScheduledProcedureGateway} backed by C5's {@link BookingRepository}
 * and enriched with examination metadata from C4's {@link OrderRepository} (and {@link SurveillancePlanRepository}
 * for booked periodic follow-ups).
 */
public class BookingScheduledProcedureGateway implements ScheduledProcedureGateway {

    private final BookingRepository bookingRepository;
    private final OrderRepository orderRepository;
    private final SurveillancePlanRepository surveillancePlanRepository;
    private final FollowUpSchedulingQueue followUpQueue;
    private final ZoneId zone;

    public BookingScheduledProcedureGateway(BookingRepository bookingRepository,
                                            OrderRepository orderRepository,
                                            ZoneId zone) {
        this(bookingRepository, orderRepository, null, null, zone);
    }

    public BookingScheduledProcedureGateway(BookingRepository bookingRepository,
                                            OrderRepository orderRepository,
                                            SurveillancePlanRepository surveillancePlanRepository,
                                            FollowUpSchedulingQueue followUpQueue,
                                            ZoneId zone) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository, "bookingRepository must not be null");
        this.orderRepository = Objects.requireNonNull(orderRepository, "orderRepository must not be null");
        this.surveillancePlanRepository = surveillancePlanRepository;
        this.followUpQueue = followUpQueue;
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
        FollowUpSchedulingQueue.QueuedFollowUp followUp = order == null && followUpQueue != null
                ? followUpQueue.findByRequestId(booking.getOrderId()).orElse(null)
                : null;
        SurveillancePlan plan = followUp != null && surveillancePlanRepository != null
                ? surveillancePlanRepository.findById(followUp.planId()).orElse(null)
                : null;
        SurveillancePlanDTO planDto = plan != null ? plan.toDTO() : null;

        String examTypeCode;
        String examTypeName;
        ModalityType modality;
        boolean requiresContrast;
        boolean requiresInformedConsent;

        if (order != null) {
            examTypeCode = order.getExamTypeCode();
            examTypeName = orderDto.examTypeName() != null ? orderDto.examTypeName() : examTypeCode;
            modality = order.getModality() != null ? order.getModality() : parseModality(booking.getModality());
            requiresContrast = order.isRequiresContrast();
            requiresInformedConsent = orderDto.consent() != null && orderDto.consent().informedConsentRequired();
        } else if (plan != null) {
            examTypeCode = plan.getExamTypeCode();
            examTypeName = planDto.examTypeName() != null ? planDto.examTypeName() : examTypeCode;
            modality = planDto.modality() != null ? planDto.modality() : parseModality(booking.getModality());
            requiresContrast = plan.isRequiresContrast();
            requiresInformedConsent = planDto.consent() != null && planDto.consent().informedConsentRequired();
        } else if (followUp != null) {
            examTypeCode = followUp.examTypeCode();
            examTypeName = followUp.examTypeName() != null ? followUp.examTypeName() : examTypeCode;
            modality = parseModality(followUp.modality() != null ? followUp.modality() : booking.getModality());
            requiresContrast = followUp.requiresContrast();
            requiresInformedConsent = false;
        } else {
            examTypeCode = booking.getModality();
            examTypeName = examTypeCode;
            modality = parseModality(booking.getModality());
            requiresContrast = false;
            requiresInformedConsent = false;
        }

        Instant scheduledAt = booking.getScheduledStart() != null
                ? booking.getScheduledStart().atZone(zone).toInstant()
                : null;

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
