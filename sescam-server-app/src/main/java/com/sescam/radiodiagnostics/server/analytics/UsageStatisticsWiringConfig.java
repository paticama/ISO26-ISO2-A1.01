package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.analytics.service.UsageStatisticsServiceImpl;
import com.sescam.radiodiagnostics.common.analytics.UsageEventSource;
import com.sescam.radiodiagnostics.common.analytics.UsageStatisticsService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditQueryService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/** Spring configuration wiring UC-ADM-05 usage statistics of C10 into the server application. */
@Configuration
public class UsageStatisticsWiringConfig {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @Bean
    public UsageEventSource usageEventSource(AuditQueryService auditQueryService) {
        return new AuditTrailUsageEventSource(auditQueryService, MADRID);
    }

    @Bean
    public UsageStatisticsService usageStatisticsService(UsageEventSource usageEventSource,
                                                         AccessControlService accessControlService,
                                                         AuditService auditService) {
        return new UsageStatisticsServiceImpl(usageEventSource, accessControlService, auditService,
                Clock.system(MADRID));
    }
}
