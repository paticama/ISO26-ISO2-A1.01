package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.admissions.service.WorklistServiceImpl;
import com.sescam.radiodiagnostics.common.admissions.WorklistService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.WorklistRepository;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class WorklistWiringConfig {
    @Bean
    public WorklistService worklistService(BookingRepository bookingRepository,
                                          WorklistRepository worklistRepository,
                                          AccessControlService accessControlService,
                                          AuditService auditService) {
        return new WorklistServiceImpl(bookingRepository, worklistRepository,
                accessControlService, auditService, Clock.systemUTC());
    }
}
