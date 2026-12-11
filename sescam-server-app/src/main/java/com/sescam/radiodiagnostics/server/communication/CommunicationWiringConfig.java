package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.catalogue.CatalogueService;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeNotFoundException;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeService;
import com.sescam.radiodiagnostics.common.communication.MessagingGateway;
import com.sescam.radiodiagnostics.common.communication.NotificationService;
import com.sescam.radiodiagnostics.common.patients.PatientDTO;
import com.sescam.radiodiagnostics.common.patients.PatientNotFoundException;
import com.sescam.radiodiagnostics.common.patients.PatientService;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.domain.NotificationPolicy;
import com.sescam.radiodiagnostics.communication.domain.PatientContactProfile;
import com.sescam.radiodiagnostics.communication.internal.NoOpMessagingGateway;
import com.sescam.radiodiagnostics.communication.internal.NotificationPolicyGateway;
import com.sescam.radiodiagnostics.communication.internal.PatientContactGateway;
import com.sescam.radiodiagnostics.communication.repository.InMemoryNotificationRepository;
import com.sescam.radiodiagnostics.communication.repository.InMemoryNotificationTemplateRepository;
import com.sescam.radiodiagnostics.communication.repository.InMemoryScheduledReminderRepository;
import com.sescam.radiodiagnostics.communication.repository.NotificationRepository;
import com.sescam.radiodiagnostics.communication.repository.NotificationTemplateRepository;
import com.sescam.radiodiagnostics.communication.repository.ScheduledReminderRepository;
import com.sescam.radiodiagnostics.communication.service.NotificationServiceImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Optional;
import java.util.Set;

/**
 * Spring configuration wiring module C8 (sescam-communication) into the server application.
 */
@Configuration
public class CommunicationWiringConfig {

    @Bean
    public NotificationRepository notificationRepository() {
        return new InMemoryNotificationRepository();
    }

    @Bean
    public ScheduledReminderRepository scheduledReminderRepository() {
        return new InMemoryScheduledReminderRepository();
    }

    @Bean
    public NotificationTemplateRepository notificationTemplateRepository() {
        return new InMemoryNotificationTemplateRepository();
    }

    @Bean
    public MessagingGateway messagingGateway() {
        return new NoOpMessagingGateway();
    }

    @Bean
    public PatientContactGateway patientContactGateway(PatientService patientService) {
        return patientId -> {
            try {
                PatientDTO patient = patientService.getPatientById(patientId, "communication-system", "ADMISSIONS_STAFF");
                return new PatientContactProfile(
                        patient.id(),
                        patient.email(),
                        patient.phone(),
                        patient.preferredChannel(),
                        false,
                        Set.of()
                );
            } catch (PatientNotFoundException ex) {
                return new PatientContactProfile(
                        patientId, null, null, PreferredNotificationChannel.EMAIL, false, Set.of());
            }
        };
    }

    @Bean
    public NotificationPolicyGateway notificationPolicyGateway(CatalogueService catalogueService,
                                                               ExamTypeService examTypeService) {
        return new NotificationPolicyGateway() {
            @Override
            public NotificationPolicy getPolicy() {
                int maxRetries = readIntParam(catalogueService, "notification.max.retries", 3);
                boolean quietEnabled = readBoolParam(catalogueService, "notification.quiet.hours.enabled", true);
                return new NotificationPolicy(24, 48, maxRetries, quietEnabled, 22, 8);
            }

            @Override
            public Optional<String> findPreparationInstructions(String examTypeCode) {
                if (examTypeCode == null || examTypeCode.isBlank()) {
                    return Optional.empty();
                }
                try {
                    ExamTypeDTO exam = examTypeService.getActiveExamType(examTypeCode.trim());
                    boolean needsPrep = exam.requiresFasting() || exam.requiresContrast()
                            || (exam.preparationGuide() != null && !exam.preparationGuide().isBlank());
                    if (!needsPrep || exam.preparationGuide() == null || exam.preparationGuide().isBlank()) {
                        return Optional.empty();
                    }
                    return Optional.of(exam.preparationGuide());
                } catch (ExamTypeNotFoundException ex) {
                    return Optional.empty();
                }
            }
        };
    }

    @Bean
    public NotificationService notificationService(NotificationRepository notificationRepository,
                                                   ScheduledReminderRepository reminderRepository,
                                                   NotificationTemplateRepository templateRepository,
                                                   PatientContactGateway patientContactGateway,
                                                   NotificationPolicyGateway notificationPolicyGateway,
                                                   MessagingGateway messagingGateway,
                                                   AccessControlService accessControlService,
                                                   AuditService auditService) {
        return new NotificationServiceImpl(
                notificationRepository,
                reminderRepository,
                templateRepository,
                patientContactGateway,
                notificationPolicyGateway,
                messagingGateway,
                accessControlService,
                auditService
        );
    }

    private static int readIntParam(CatalogueService catalogueService, String key, int fallback) {
        try {
            return Integer.parseInt(catalogueService.getParameter(key, "communication-system", "ADMINISTRATOR").currentValue());
        } catch (RuntimeException ex) {
            return fallback;
        }
    }

    private static boolean readBoolParam(CatalogueService catalogueService, String key, boolean fallback) {
        try {
            return Boolean.parseBoolean(catalogueService.getParameter(key, "communication-system", "ADMINISTRATOR").currentValue());
        } catch (RuntimeException ex) {
            return fallback;
        }
    }
}
