package com.sescam.radiodiagnostics.communication.service;

import com.sescam.radiodiagnostics.common.admissions.BookingChangedEvent;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.communication.ChannelDeliveryResult;
import com.sescam.radiodiagnostics.common.communication.DuplicateNotificationEventException;
import com.sescam.radiodiagnostics.common.communication.InvalidNotificationDataException;
import com.sescam.radiodiagnostics.common.communication.MessagingGateway;
import com.sescam.radiodiagnostics.common.communication.NotificationChannel;
import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
import com.sescam.radiodiagnostics.common.communication.NotificationDeliveryStatus;
import com.sescam.radiodiagnostics.common.communication.NotificationNotFoundException;
import com.sescam.radiodiagnostics.common.communication.NotificationType;
import com.sescam.radiodiagnostics.common.communication.TemplateNotFoundException;
import com.sescam.radiodiagnostics.common.communication.UnauthorizedNotificationAccessException;
import com.sescam.radiodiagnostics.common.diagnostics.ReportAvailabilityEvent;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.domain.NotificationPolicy;
import com.sescam.radiodiagnostics.communication.domain.PatientContactProfile;
import com.sescam.radiodiagnostics.communication.internal.NotificationPolicyGateway;
import com.sescam.radiodiagnostics.communication.internal.PatientContactGateway;
import com.sescam.radiodiagnostics.communication.repository.InMemoryNotificationRepository;
import com.sescam.radiodiagnostics.communication.repository.InMemoryNotificationTemplateRepository;
import com.sescam.radiodiagnostics.communication.repository.InMemoryScheduledReminderRepository;
import com.sescam.radiodiagnostics.communication.repository.NotificationTemplateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-01T12:00:00Z");

    private InMemoryNotificationRepository notificationRepo;
    private InMemoryScheduledReminderRepository reminderRepo;
    private NotificationTemplateRepository templateRepo;
    private PatientContactGateway patientGateway;
    private NotificationPolicyGateway policyGateway;
    private MessagingGateway messagingGateway;
    private AccessControlService accessControl;
    private AuditService auditService;
    private NotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        notificationRepo = new InMemoryNotificationRepository();
        reminderRepo = new InMemoryScheduledReminderRepository();
        templateRepo = new InMemoryNotificationTemplateRepository();
        patientGateway = mock(PatientContactGateway.class);
        policyGateway = mock(NotificationPolicyGateway.class);
        messagingGateway = mock(MessagingGateway.class);
        accessControl = AccessControlService.standardRolesOnly();
        auditService = mock(AuditService.class);

        when(patientGateway.getContactProfile("PAT-1")).thenReturn(new PatientContactProfile(
                "PAT-1", "pat1@example.com", "+34600000001",
                PreferredNotificationChannel.EMAIL, false, Set.of()));
        when(policyGateway.getPolicy()).thenReturn(NotificationPolicy.defaults());
        when(policyGateway.findPreparationInstructions("CT-ABDOMEN"))
                .thenReturn(Optional.of("Fast for 6 hours before the scan."));
        when(policyGateway.findPreparationInstructions("XR-CHEST"))
                .thenReturn(Optional.empty());
        when(messagingGateway.send(anyString(), any(), anyString(), anyString()))
                .thenAnswer(inv -> ChannelDeliveryResult.success(inv.getArgument(1), "EXT-1", NOW));

        service = new NotificationServiceImpl(
                notificationRepo, reminderRepo, templateRepo,
                patientGateway, policyGateway, messagingGateway,
                accessControl, auditService, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void bookingCreatedDispatchesNoticeAndSchedulesDuePrepAndReminder() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 4, 12, 0);
        BookingChangedEvent event = new BookingChangedEvent(
                "BKG-1", "ORD-1", "PAT-1", "SLOT-1", BookingStatus.BOOKED, start, NOW);

        NotificationDTO booked = service.handleBookingChanged(event, "CT-ABDOMEN", "CT Room 2");
        assertEquals(NotificationType.APPOINTMENT_BOOKED, booked.type());
        assertEquals(NotificationDeliveryStatus.SENT, booked.overallStatus());
        assertEquals("BKG-1", booked.linkedAppointmentId());
        verify(messagingGateway).send("pat1@example.com", NotificationChannel.EMAIL,
                booked.title(), booked.message());

        // 48h before start: preparation instructions due, reminder not due yet
        List<NotificationDTO> prepRun = service.processDueReminders(Instant.parse("2026-12-02T12:00:00Z"));
        assertEquals(1, prepRun.size());
        assertEquals(NotificationType.PREPARATION_INSTRUCTIONS, prepRun.get(0).type());
        assertTrue(prepRun.get(0).message().contains("Fast for 6 hours"));

        // 24h before start: appointment reminder due
        List<NotificationDTO> remRun = service.processDueReminders(Instant.parse("2026-12-03T12:00:00Z"));
        assertEquals(1, remRun.size());
        assertEquals(NotificationType.APPOINTMENT_REMINDER, remRun.get(0).type());
    }

    @Test
    void preparationNotificationSkippedWhenExamRequiresNoPreparation() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 4, 12, 0);
        service.handleBookingChanged(new BookingChangedEvent(
                "BKG-2", "ORD-2", "PAT-1", "SLOT-2", BookingStatus.BOOKED, start, NOW),
                "XR-CHEST", "X-Ray Room 1");

        List<NotificationDTO> prepRun = service.processDueReminders(Instant.parse("2026-12-02T12:00:00Z"));
        assertTrue(prepRun.isEmpty());
    }

    @Test
    void a2CancelledAppointmentSuppressesRemindersAndRescheduleReplacesThem() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 4, 12, 0);
        service.handleBookingChanged(new BookingChangedEvent(
                "BKG-3", "ORD-3", "PAT-1", "SLOT-3", BookingStatus.BOOKED, start, NOW),
                "CT-ABDOMEN", "Room 1");

        // Reschedule moves appointment to Dec 6
        LocalDateTime newStart = LocalDateTime.of(2026, 12, 6, 12, 0);
        NotificationDTO resched = service.handleBookingChanged(new BookingChangedEvent(
                "BKG-3", "ORD-3", "PAT-1", "SLOT-4", BookingStatus.RESCHEDULED, newStart, NOW.plusSeconds(60)),
                "CT-ABDOMEN", "Room 2");
        assertEquals(NotificationType.APPOINTMENT_RESCHEDULED, resched.type());

        // Old Dec 3 reminder date should NOT fire now
        assertTrue(service.processDueReminders(Instant.parse("2026-12-03T12:00:00Z")).isEmpty());

        // Cancel booking before Dec 4
        NotificationDTO cancelled = service.handleBookingChanged(new BookingChangedEvent(
                "BKG-3", "ORD-3", "PAT-1", "SLOT-4", BookingStatus.CANCELLED, newStart, NOW.plusSeconds(120)),
                "CT-ABDOMEN", "Room 2");
        assertEquals(NotificationType.APPOINTMENT_CANCELLED, cancelled.type());

        // Even at Dec 5 (24h before Dec 6), no reminder is sent for cancelled booking
        assertTrue(service.processDueReminders(Instant.parse("2026-12-05T12:00:00Z")).isEmpty());
    }

    @Test
    void reportAvailabilityNoticeContainsNoClinicalContent() {
        ReportAvailabilityEvent event = new ReportAvailabilityEvent(
                "REP-10", "EXE-10", "ORD-10", "PAT-1", true, false, NOW);

        NotificationDTO notif = service.handleReportAvailable(event);
        assertEquals(NotificationType.REPORT_AVAILABLE, notif.type());
        assertEquals("REP-10", notif.linkedReportId());
        assertEquals("EXE-10", notif.linkedExecutionId());
        assertFalse(notif.message().toLowerCase().contains("critical"));
        assertTrue(notif.message().toLowerCase().contains("patient portal"));

        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(messagingGateway).send(anyString(), any(), anyString(), bodyCaptor.capture());
        assertFalse(bodyCaptor.getValue().toLowerCase().contains("findings"));
    }

    @Test
    void a3DuplicateEventIsRejectedAndSendsOnlyOnce() {
        ReportAvailabilityEvent event = new ReportAvailabilityEvent(
                "REP-11", "EXE-11", "ORD-11", "PAT-1", false, true, NOW);
        service.handleReportAvailable(event);

        assertThrows(DuplicateNotificationEventException.class, () -> service.handleReportAvailable(event));
        verify(messagingGateway, times(1)).send(anyString(), any(), anyString(), anyString());
    }

    @Test
    void a1DeliveryFailureKeepsPortalInboxAvailableAndRetriesLater() {
        when(messagingGateway.send(anyString(), any(), anyString(), anyString()))
                .thenReturn(ChannelDeliveryResult.failure(NotificationChannel.EMAIL, "Gateway timeout", NOW))
                .thenReturn(ChannelDeliveryResult.success(NotificationChannel.EMAIL, "EXT-OK", NOW.plusSeconds(60)));

        NotificationDTO failed = service.handleReportAvailable(new ReportAvailabilityEvent(
                "REP-12", "EXE-12", "ORD-12", "PAT-1", false, false, NOW));
        assertEquals(NotificationDeliveryStatus.FAILED, failed.overallStatus());
        assertEquals(NotificationDeliveryStatus.SENT, failed.channelStatuses().get(NotificationChannel.PORTAL_INBOX));
        assertEquals("Gateway timeout", failed.lastError());

        List<NotificationDTO> retried = service.retryFailedNotifications(NOW.plusSeconds(60));
        assertEquals(1, retried.size());
        assertEquals(NotificationDeliveryStatus.SENT, retried.get(0).overallStatus());
        assertEquals(2, retried.get(0).attemptCount());
    }

    @Test
    void a4MissingContactChannelDeliversToPortalOnlyAndFlagsIssue() {
        when(patientGateway.getContactProfile("PAT-NOCONTACT")).thenReturn(new PatientContactProfile(
                "PAT-NOCONTACT", null, "", PreferredNotificationChannel.EMAIL, false, Set.of()));

        NotificationDTO dto = service.handleReportAvailable(new ReportAvailabilityEvent(
                "REP-13", "EXE-13", "ORD-13", "PAT-NOCONTACT", false, false, NOW));

        assertEquals(NotificationDeliveryStatus.PORTAL_ONLY, dto.overallStatus());
        assertTrue(dto.missingContactChannel());
        assertEquals(NotificationDeliveryStatus.SENT, dto.channelStatuses().get(NotificationChannel.PORTAL_INBOX));
        verify(messagingGateway, never()).send(anyString(), any(), anyString(), anyString());

        List<NotificationDTO> issues = service.listChannelIssues("ADM-1", "ADMISSIONS_STAFF");
        assertEquals(1, issues.size());
        assertEquals(dto.notificationId(), issues.get(0).notificationId());
    }

    @Test
    void a5OptOutSkipsExternalChannelsWithoutFlaggingMissingContact() {
        when(patientGateway.getContactProfile("PAT-OPTOUT")).thenReturn(new PatientContactProfile(
                "PAT-OPTOUT", "optout@example.com", "+34600000099",
                PreferredNotificationChannel.NONE, false, Set.of()));

        NotificationDTO dto = service.handleReportAvailable(new ReportAvailabilityEvent(
                "REP-14", "EXE-14", "ORD-14", "PAT-OPTOUT", false, false, NOW));

        assertEquals(NotificationDeliveryStatus.PORTAL_ONLY, dto.overallStatus());
        assertFalse(dto.missingContactChannel());
        verify(messagingGateway, never()).send(anyString(), any(), anyString(), anyString());
    }

    @Test
    void quietHoursDeferScheduledReminderUntilDaytime() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 4, 12, 0);
        service.handleBookingChanged(new BookingChangedEvent(
                "BKG-Q", "ORD-Q", "PAT-1", "SLOT-Q", BookingStatus.BOOKED, start, NOW),
                "XR-CHEST", "Room 1");

        // 23:00 UTC is inside quiet hours (22-08) -> external deferred as PENDING, portal SENT
        List<NotificationDTO> deferred = service.processDueReminders(Instant.parse("2026-12-03T23:00:00Z"));
        assertEquals(1, deferred.size());
        assertEquals(NotificationDeliveryStatus.PENDING, deferred.get(0).overallStatus());
        assertEquals(NotificationDeliveryStatus.SENT,
                deferred.get(0).channelStatuses().get(NotificationChannel.PORTAL_INBOX));

        // Daytime retry dispatches deferred reminder
        List<NotificationDTO> flushed = service.retryFailedNotifications(Instant.parse("2026-12-04T09:00:00Z"));
        assertEquals(1, flushed.size());
        assertEquals(NotificationDeliveryStatus.SENT, flushed.get(0).overallStatus());
    }

    @Test
    void patientInboxAccessEnforcesOwnershipAndMarksRead() {
        NotificationDTO created = service.handleReportAvailable(new ReportAvailabilityEvent(
                "REP-15", "EXE-15", "ORD-15", "PAT-1", false, false, NOW));

        List<NotificationDTO> inbox = service.listPatientInbox("PAT-1", "PAT-1", "PATIENT");
        assertEquals(1, inbox.size());

        NotificationDTO loaded = service.getNotification(created.notificationId(), "PAT-1", "PATIENT");
        assertFalse(loaded.read());

        NotificationDTO read = service.markAsRead(created.notificationId(), "PAT-1", "PATIENT");
        assertTrue(read.read());

        assertThrows(UnauthorizedNotificationAccessException.class,
                () -> service.listPatientInbox("PAT-1", "PAT-2", "PATIENT"));
        assertThrows(UnauthorizedNotificationAccessException.class,
                () -> service.getNotification(created.notificationId(), "PAT-2", "PATIENT"));
        assertThrows(UnauthorizedNotificationAccessException.class,
                () -> service.listChannelIssues("PAT-1", "PATIENT"));
        assertThrows(NotificationNotFoundException.class,
                () -> service.getNotification("NOTIF-MISSING", "PAT-1", "PATIENT"));
    }

    @Test
    void missingTemplateAndInvalidInputsThrowExplicitExceptions() {
        NotificationServiceImpl noTemplates = new NotificationServiceImpl(
                notificationRepo, reminderRepo, type -> Optional.empty(),
                patientGateway, policyGateway, messagingGateway,
                accessControl, auditService, Clock.fixed(NOW, ZoneOffset.UTC));

        assertThrows(TemplateNotFoundException.class, () -> noTemplates.handleReportAvailable(
                new ReportAvailabilityEvent("REP-1", "EXE-1", "ORD-1", "PAT-1", false, false, NOW)));
        assertThrows(InvalidNotificationDataException.class, () -> service.handleReportAvailable(null));
        assertThrows(InvalidNotificationDataException.class, () -> service.handleBookingChanged(null, null, null));
        assertThrows(InvalidNotificationDataException.class, () -> service.listPatientInbox(" ", "PAT-1", "PATIENT"));
        verify(auditService, never()).recordEvent(any(AuditEventDTO.class));
    }
}
