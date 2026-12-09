package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.analytics.service.OperationalMetricsServiceImpl;
import com.sescam.radiodiagnostics.common.analytics.OperationalDataGateway;
import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsService;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsDataGateway;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Spring configuration wiring UC-PHY-06 of C10 (sescam-analytics) into the server application. Room capacity reuses
 * the {@link OperationalDataGateway} of UC-AAD-06 (C3 schedules).
 */
@Configuration
public class OperationalMetricsWiringConfig {

    @Bean
    public OrderMetricsDataGateway orderMetricsDataGateway(OrderRepository orderRepository,
                                                           SurveillancePlanRepository surveillancePlanRepository,
                                                           BookingRepository bookingRepository) {
        return new OrderMetricsDataAdapter(orderRepository, surveillancePlanRepository, bookingRepository);
    }

    @Bean
    public OperationalMetricsService operationalMetricsService(OrderMetricsDataGateway orderMetricsDataGateway,
                                                               OperationalDataGateway operationalDataGateway,
                                                               AccessControlService accessControlService,
                                                               AuditService auditService) {
        return new OperationalMetricsServiceImpl(orderMetricsDataGateway, operationalDataGateway,
                accessControlService, auditService);
    }
}
