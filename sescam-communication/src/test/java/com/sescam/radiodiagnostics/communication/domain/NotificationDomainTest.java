package com.sescam.radiodiagnostics.communication.domain;

import com.sescam.radiodiagnostics.common.communication.NotificationChannel;
import com.sescam.radiodiagnostics.common.communication.NotificationDeliveryStatus;
import com.sescam.radiodiagnostics.common.communication.NotificationType;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.communication.internal.DefaultNotificationPolicyGateway;
import com.sescam.radiodiagnostics.communication.internal.NoOpMessagingGateway;
import com.sescam.radiodiagnostics.communication.internal.NoOpPatientContactGateway;
import com.sescam.radiodiagnostics.communication.internal.NotificationContentSanitizer;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationDomainTest {

    @Test
    void notificationTracksChannelTransitionsAndRetries() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        Notification n = new Notification("N-1", "E-1", "PAT-1", NotificationType.APPOINTMENT_BOOKED,
                "Title", "Body", 2, false, "BKG-1", null, null, t0, t0);

        assertEquals(NotificationDeliveryStatus.SENT, n.getChannelStatuses().get(NotificationChannel.PORTAL_INBOX));
        assertEquals(NotificationDeliveryStatus.PORTAL_ONLY, n.getOverallStatus());

        n.markExternalPending(NotificationChannel.EMAIL);
        assertTrue(n.hasPendingExternal());
        assertEquals(NotificationDeliveryStatus.PENDING, n.getOverallStatus());

        n.markExternalFailed(NotificationChannel.EMAIL, "SMTP error", t0.plusSeconds(10));
        assertEquals(NotificationDeliveryStatus.FAILED, n.getOverallStatus());
        assertEquals(1, n.getAttemptCount());
        assertTrue(n.canRetry());

        n.markExternalSent(NotificationChannel.EMAIL, t0.plusSeconds(20));
        assertEquals(NotificationDeliveryStatus.SENT, n.getOverallStatus());
        assertNull(n.getLastError());

        n.markRead();
        assertTrue(n.isRead());
    }

    @Test
    void notificationSuppressesPendingExternalWithoutTouchingPortalInbox() {
        Instant t0 = Instant.parse("2026-12-01T10:00:00Z");
        Notification n = new Notification("N-2", "E-2", "PAT-1", NotificationType.APPOINTMENT_REMINDER,
                "Reminder", "Body", 3, false, "BKG-1", null, null, t0, t0);
        n.markExternalPending(NotificationChannel.SMS);
        n.suppressPendingExternal(t0.plusSeconds(30));

        assertEquals(NotificationDeliveryStatus.SUPPRESSED, n.getOverallStatus());
        assertEquals(NotificationDeliveryStatus.SENT, n.getChannelStatuses().get(NotificationChannel.PORTAL_INBOX));
        assertEquals(NotificationDeliveryStatus.SUPPRESSED, n.getChannelStatuses().get(NotificationChannel.SMS));
    }

    @Test
    void templateSubstitutesVariablesSafely() {
        NotificationTemplate tpl = new NotificationTemplate(
                NotificationType.APPOINTMENT_BOOKED,
                "Booked {bookingId}",
                "Date {scheduledStart} at {location}"
        );
        assertEquals("Booked BKG-1", tpl.renderSubject(Map.of("bookingId", "BKG-1")));
        assertEquals("Date 2026-12-05 09:00 at Room 1",
                tpl.renderBody(Map.of("scheduledStart", "2026-12-05 09:00", "location", "Room 1")));
    }

    @Test
    void policyEvaluatesQuietHoursAcrossMidnightAndSameDay() {
        NotificationPolicy overnight = new NotificationPolicy(24, 48, 3, true, 22, 8);
        assertTrue(overnight.isInQuietHours(Instant.parse("2026-12-01T23:00:00Z")));
        assertTrue(overnight.isInQuietHours(Instant.parse("2026-12-01T05:00:00Z")));
        assertFalse(overnight.isInQuietHours(Instant.parse("2026-12-01T12:00:00Z")));

        NotificationPolicy disabled = new NotificationPolicy(24, 48, 3, false, 22, 8);
        assertFalse(disabled.isInQuietHours(Instant.parse("2026-12-01T23:00:00Z")));
    }

    @Test
    void sanitizerMasksForbiddenClinicalFindings() {
        assertEquals("Appointment tomorrow at 09:00",
                NotificationContentSanitizer.sanitizeForExternalChannel("Appointment tomorrow at 09:00"));
        assertTrue(NotificationContentSanitizer.sanitizeForExternalChannel("Findings: pulmonary carcinoma")
                .contains("patient portal"));
    }

    @Test
    void standInGatewaysAndProfileBehaveAsExpected() {
        PatientContactProfile profile = new PatientContactProfile(
                "PAT-1", "pat@example.com", "+34600111222",
                PreferredNotificationChannel.EMAIL, true, Set.of(NotificationChannel.SMS));
        assertTrue(profile.hasAnyExternalAddress());
        assertFalse(profile.isOptedOutCompletely());
        assertEquals("pat@example.com", profile.addressFor(NotificationChannel.EMAIL));
        assertEquals("push://PAT-1", profile.addressFor(NotificationChannel.PUSH));

        NoOpMessagingGateway msgGw = new NoOpMessagingGateway();
        assertTrue(msgGw.send("pat@example.com", NotificationChannel.EMAIL, "Hi", "Body").delivered());
        assertFalse(msgGw.send("", NotificationChannel.EMAIL, "Hi", "Body").delivered());

        assertEquals("pat-1@patient.sescam.local",
                new NoOpPatientContactGateway().getContactProfile("PAT-1").email());
        DefaultNotificationPolicyGateway polGw = new DefaultNotificationPolicyGateway();
        assertEquals(3, polGw.getPolicy().maxRetries());
        assertTrue(polGw.findPreparationInstructions("CT-CHEST").isPresent());
        assertTrue(polGw.findPreparationInstructions(" ").isEmpty());
    }

    @Test
    void scheduledReminderTracksDueAndDispatchedFlags() {
        Instant appt = Instant.parse("2026-12-05T10:00:00Z");
        ScheduledReminder rem = new ScheduledReminder(
                "REM-1", "BKG-1", "PAT-1", "CT-CHEST", "Room 2",
                LocalDateTime.of(2026, 12, 5, 10, 0),
                appt,
                appt.minusSeconds(24 * 3600),
                appt.minusSeconds(48 * 3600));

        assertFalse(rem.isPreparationDue(appt.minusSeconds(50 * 3600)));
        assertTrue(rem.isPreparationDue(appt.minusSeconds(48 * 3600)));
        rem.markPreparationDispatched();
        assertFalse(rem.isPreparationDue(appt.minusSeconds(40 * 3600)));

        assertTrue(rem.isReminderDue(appt.minusSeconds(12 * 3600)));
        rem.markReminderDispatched();
        assertFalse(rem.isReminderDue(appt.minusSeconds(6 * 3600)));
    }
}
