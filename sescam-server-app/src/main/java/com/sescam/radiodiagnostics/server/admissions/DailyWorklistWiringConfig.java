package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.admissions.service.DailyWorklistServiceImpl;
import com.sescam.radiodiagnostics.common.admissions.DailyWorklistService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/** UC-AAD-04 service wiring. */
@Configuration
public class DailyWorklistWiringConfig {
    @Bean
    public DailyWorklistService dailyWorklistService(BookingRepository bookingRepository,
                                                     AccessControlService accessControlService,
                                                     AuditService auditService) {
        return new DailyWorklistServiceImpl(bookingRepository, accessControlService, auditService, Clock.systemUTC());
    }
}
