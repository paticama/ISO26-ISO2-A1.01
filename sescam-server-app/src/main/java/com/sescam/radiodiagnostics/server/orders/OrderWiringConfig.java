package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingService;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineService;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeService;
import com.sescam.radiodiagnostics.common.orders.FollowUpBookingLookupGateway;
import com.sescam.radiodiagnostics.common.orders.LinkedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.OrderBookingGateway;
import com.sescam.radiodiagnostics.common.orders.OrderEventPublisher;
import com.sescam.radiodiagnostics.common.orders.OrderService;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingService;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpService;
import com.sescam.radiodiagnostics.common.orders.PatientSafetyGateway;
import com.sescam.radiodiagnostics.common.orders.SurveillanceEventPublisher;
import com.sescam.radiodiagnostics.common.orders.SurveillanceService;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.internal.InMemoryClinicalGuidelineService;
import com.sescam.radiodiagnostics.orders.internal.InMemoryExamTypeService;
import com.sescam.radiodiagnostics.orders.internal.NoOpPatientSafetyGateway;
import com.sescam.radiodiagnostics.orders.internal.NoOpSurveillanceEventPublisher;
import com.sescam.radiodiagnostics.orders.repository.InMemoryOrderRepository;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import com.sescam.radiodiagnostics.orders.service.OrderServiceImpl;
import com.sescam.radiodiagnostics.orders.service.OrderTrackingServiceImpl;
import com.sescam.radiodiagnostics.orders.service.PatientFollowUpServiceImpl;
import com.sescam.radiodiagnostics.orders.service.SurveillanceServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

import java.util.Comparator;

/**
 * Spring configuration wiring module C4 (sescam-orders) into the server application.
 *
 * <p>Three beans are stand-ins for modules that do not exist yet and must be replaced when they do: the examination
 * catalogue (C2), the EHR safety connector (C9) and the order subscriber (C5). UC-PHY-02 adds a fourth: the
 * follow-up subscriber, to be replaced when the waitlist of C5 (UC-AAD-03) exists.
 *
 * <p>UC-PHY-03: the tracking service also receives the booking, execution and report events through
 * {@link OrderStatusEventBridge}, and releases appointments through {@link BookingServiceOrderGateway}.
 */
@Configuration
public class OrderWiringConfig {

    @Bean
    public OrderRepository orderRepository() {
        return new InMemoryOrderRepository();
    }

    @Bean
    public ExamTypeService examTypeService() {
        return new InMemoryExamTypeService();
    }

    @Bean
    public PatientSafetyGateway patientSafetyGateway() {
        return new NoOpPatientSafetyGateway();
    }

    /**
     * ADR-014 C4 -> C5 order-created event subscriber hook: ensures any stale booked flag for the order id
     * is cleared in C5's pending-order gateway (new orders are read directly from {@link OrderRepository}).
     */
    @Bean
    public OrderEventPublisher orderEventPublisher(PendingOrderGateway pendingOrderGateway) {
        return event -> {
            if (event != null && event.orderId() != null) {
                pendingOrderGateway.markOrderPending(event.orderId());
            }
        };
    }

    @Bean
    public OrderService orderService(OrderRepository orderRepository,
                                     ExamTypeService examTypeService,
                                     PatientSafetyGateway patientSafetyGateway,
                                     AccessControlService accessControlService,
                                     AuditService auditService,
                                     OrderEventPublisher orderEventPublisher) {
        return new OrderServiceImpl(orderRepository, examTypeService, patientSafetyGateway, accessControlService,
                auditService, orderEventPublisher);
    }

    @Bean
    public SurveillancePlanRepository surveillancePlanRepository() {
        return new InMemorySurveillancePlanRepository();
    }

    @Bean
    public SurveillanceEventPublisher surveillanceEventPublisher() {
        return new NoOpSurveillanceEventPublisher();
    }

    @Bean
    public SurveillanceService surveillanceService(SurveillancePlanRepository surveillancePlanRepository,
                                                   ExamTypeService examTypeService,
                                                   PatientSafetyGateway patientSafetyGateway,
                                                   AccessControlService accessControlService,
                                                   AuditService auditService,
                                                   SurveillanceEventPublisher surveillanceEventPublisher) {
        return new SurveillanceServiceImpl(surveillancePlanRepository, examTypeService, patientSafetyGateway,
                accessControlService, auditService, surveillanceEventPublisher);
    }

    /**
     * Lazy: C5 publishes its booking events to C4 (through {@link OrderStatusEventBridge}) and C4 cancels bookings
     * through C5, so the booking service is resolved on first use to avoid a creation cycle.
     */
    @Bean
    public OrderBookingGateway orderBookingGateway(@Lazy BookingService bookingService) {
        return new BookingServiceOrderGateway(bookingService);
    }

    @Bean
    public OrderTrackingServiceImpl orderTrackingService(OrderRepository orderRepository,
                                                         AccessControlService accessControlService,
                                                         AuditService auditService,
                                                         OrderBookingGateway orderBookingGateway,
                                                         ScheduleService scheduleService) {
        return new OrderTrackingServiceImpl(orderRepository, accessControlService, auditService, orderBookingGateway,
                scheduleService);
    }

    /** UC-PAT-04: stand-in clinical guidelines service for C2 until C2 exposes guideline administration. */
    @Bean
    public ClinicalGuidelineService clinicalGuidelineService() {
        return new InMemoryClinicalGuidelineService();
    }

    /** UC-PAT-04 (A2): resolves booked or completed appointments in C5 matching a patient's surveillance plan. */
    @Bean
    public FollowUpBookingLookupGateway followUpBookingLookupGateway(BookingRepository bookingRepository) {
        return (patientId, planId, planNumber) -> bookingRepository.findAll().stream()
                .filter(b -> b.isOwnedBy(patientId))
                .filter(b -> b.getStatus() != BookingStatus.CANCELLED)
                .filter(b -> matchesPlan(b.getOrderId(), planId, planNumber))
                .sorted(Comparator.comparing(b -> b.getScheduledStart()))
                .findFirst()
                .map(b -> new LinkedAppointmentDTO(
                        b.getBookingId(), b.getScheduledStart(), b.getLocationId(), b.getResourceId(), b.getStatus()));
    }

    @Bean
    public PatientFollowUpService patientFollowUpService(SurveillancePlanRepository surveillancePlanRepository,
                                                         ClinicalGuidelineService clinicalGuidelineService,
                                                         FollowUpBookingLookupGateway followUpBookingLookupGateway,
                                                         AccessControlService accessControlService,
                                                         AuditService auditService) {
        return new PatientFollowUpServiceImpl(surveillancePlanRepository, clinicalGuidelineService,
                followUpBookingLookupGateway, accessControlService, auditService);
    }

    private static boolean matchesPlan(String orderId, String planId, String planNumber) {
        if (orderId == null) {
            return false;
        }
        return orderId.equals(planId) || orderId.equals(planNumber)
                || (planId != null && orderId.startsWith(planId + "-"))
                || (planNumber != null && orderId.startsWith(planNumber + "-"));
    }
}
