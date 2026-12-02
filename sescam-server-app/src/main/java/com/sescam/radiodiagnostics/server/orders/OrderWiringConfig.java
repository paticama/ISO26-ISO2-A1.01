package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeService;
import com.sescam.radiodiagnostics.common.orders.OrderEventPublisher;
import com.sescam.radiodiagnostics.common.orders.OrderService;
import com.sescam.radiodiagnostics.common.orders.PatientSafetyGateway;
import com.sescam.radiodiagnostics.common.orders.SurveillanceEventPublisher;
import com.sescam.radiodiagnostics.common.orders.SurveillanceService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.internal.InMemoryExamTypeService;
import com.sescam.radiodiagnostics.orders.internal.NoOpOrderEventPublisher;
import com.sescam.radiodiagnostics.orders.internal.NoOpPatientSafetyGateway;
import com.sescam.radiodiagnostics.orders.internal.NoOpSurveillanceEventPublisher;
import com.sescam.radiodiagnostics.orders.repository.InMemoryOrderRepository;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import com.sescam.radiodiagnostics.orders.service.OrderServiceImpl;
import com.sescam.radiodiagnostics.orders.service.SurveillanceServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration wiring module C4 (sescam-orders) into the server application.
 *
 * <p>Three beans are stand-ins for modules that do not exist yet and must be replaced when they do: the examination
 * catalogue (C2), the EHR safety connector (C9) and the order subscriber (C5). UC-PHY-02 adds a fourth: the
 * follow-up subscriber, to be replaced when the waitlist of C5 (UC-AAD-03) exists.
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

    @Bean
    public OrderEventPublisher orderEventPublisher() {
        return new NoOpOrderEventPublisher();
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
}
