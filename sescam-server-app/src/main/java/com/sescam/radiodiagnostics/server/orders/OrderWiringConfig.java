package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingService;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineService;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeService;
import com.sescam.radiodiagnostics.common.orders.FollowUpBookingLookupGateway;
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
import com.sescam.radiodiagnostics.orders.internal.InMemoryExamTypeService;
import com.sescam.radiodiagnostics.orders.repository.InMemoryOrderRepository;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import com.sescam.radiodiagnostics.orders.service.OrderServiceImpl;
import com.sescam.radiodiagnostics.orders.service.OrderTrackingServiceImpl;
import com.sescam.radiodiagnostics.orders.service.PatientFollowUpServiceImpl;
import com.sescam.radiodiagnostics.orders.service.SurveillanceServiceImpl;
import com.sescam.radiodiagnostics.patients.repository.PatientRepository;
import com.sescam.radiodiagnostics.server.admissions.FollowUpSchedulingQueue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * Spring configuration wiring module C4 (sescam-orders) into the server application.
 *
 * <p>The examination catalogue ({@link ExamTypeService}) uses {@link InMemoryExamTypeService} until C2 exposes
 * {@code ExamTypeService}. Patient safety constraints ({@link PatientSafetyGateway}) are resolved from C6's
 * {@link PatientRepository} via {@link PatientRepositoryPatientSafetyGateway} (Transition Audit F2). The C4 → C5
 * hand-offs for single orders ({@link OrderEventPublisher}) and periodic surveillance follow-ups
 * ({@link SurveillanceEventPublisher} via {@link FollowUpSchedulingQueue}) are wired to C5's
 * {@link PendingOrderGateway}, and UC-PAT-04 resolves linked C5 appointments through
 * {@link BookingRepositoryFollowUpLookupGateway}.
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
    public PatientSafetyGateway patientSafetyGateway(PatientRepository patientRepository) {
        return new PatientRepositoryPatientSafetyGateway(patientRepository);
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
    public FollowUpSchedulingQueue followUpSchedulingQueue(SurveillancePlanRepository surveillancePlanRepository,
                                                           ExamTypeService examTypeService) {
        return new FollowUpSchedulingQueue(surveillancePlanRepository, examTypeService);
    }

    /**
     * ADR-014 C4 -> C5 follow-up hand-off (UC-PHY-02): enqueues each surveillance follow-up occurrence for
     * Admissions (UC-AAD-03 waitlist and UC-AAD-05 booking).
     */
    @Bean
    public SurveillanceEventPublisher surveillanceEventPublisher(FollowUpSchedulingQueue followUpSchedulingQueue) {
        return followUpSchedulingQueue::enqueue;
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

    /**
     * UC-PAT-04 (A2): resolves active or completed C5 bookings associated with a surveillance plan through
     * the explicit request links registered by {@link FollowUpSchedulingQueue}.
     */
    @Bean
    public FollowUpBookingLookupGateway followUpBookingLookupGateway(BookingRepository bookingRepository,
                                                                     FollowUpSchedulingQueue followUpSchedulingQueue) {
        return new BookingRepositoryFollowUpLookupGateway(bookingRepository, followUpSchedulingQueue);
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
}
