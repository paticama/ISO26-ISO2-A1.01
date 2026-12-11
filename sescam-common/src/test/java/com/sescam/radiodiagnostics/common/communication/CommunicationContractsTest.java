package com.sescam.radiodiagnostics.common.communication;

import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommunicationContractsTest {

    @Test
    void exceptionsExposeExpectedErrorCodes() {
        assertEquals(NotificationErrorCode.NOTIFICATION_FAILED, new NotificationFailedException("fail").getCode());
        assertEquals(NotificationErrorCode.NO_CONTACT_CHANNEL, new NoContactChannelException("none").getCode());
        assertEquals(NotificationErrorCode.TEMPLATE_NOT_FOUND, new TemplateNotFoundException("missing").getCode());
        assertEquals(NotificationErrorCode.DUPLICATE_EVENT, new DuplicateNotificationEventException("dup").getCode());
        assertEquals(NotificationErrorCode.NOTIFICATION_NOT_FOUND, new NotificationNotFoundException("nf").getCode());
        assertEquals(NotificationErrorCode.INVALID_NOTIFICATION_DATA, new InvalidNotificationDataException("bad").getCode());
        assertEquals(NotificationErrorCode.ACCESS_DENIED, new UnauthorizedNotificationAccessException("denied").getCode());
    }

    @Test
    void channelDeliveryResultFactoriesPopulateFields() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        ChannelDeliveryResult ok = ChannelDeliveryResult.success(NotificationChannel.EMAIL, "msg-1", now);
        assertTrue(ok.delivered());
        assertEquals("msg-1", ok.providerMessageId());
        assertNull(ok.errorMessage());

        ChannelDeliveryResult fail = ChannelDeliveryResult.failure(NotificationChannel.SMS, "timeout", now);
        assertFalse(fail.delivered());
        assertNull(fail.providerMessageId());
        assertEquals("timeout", fail.errorMessage());
    }

    @Test
    void notificationDtoHoldsPortalAndChannelMetadata() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        NotificationDTO dto = new NotificationDTO(
                "NOTIF-1", "EVT-1", "PAT-1", NotificationType.REPORT_AVAILABLE,
                "Report available", "Your report is ready in the portal.",
                Map.of(NotificationChannel.PORTAL_INBOX, NotificationDeliveryStatus.SENT),
                NotificationDeliveryStatus.PORTAL_ONLY, 1, 3, true, false,
                null, "REP-1", "EXE-1", now, now, now, null);
        assertEquals("NOTIF-1", dto.notificationId());
        assertTrue(dto.missingContactChannel());
        assertFalse(dto.read());
    }

    @Test
    void accessControlDefaultsDistinguishPatientsAndStaff() {
        AccessControlService acs = AccessControlService.standardRolesOnly();
        assertTrue(acs.canConsultNotifications("PAT-1", "PATIENT"));
        assertFalse(acs.canConsultNotifications("ADM-1", "ADMISSIONS_STAFF"));
        assertTrue(acs.canManageNotifications("ADM-1", "ADMISSIONS_STAFF"));
        assertTrue(acs.canManageNotifications("sys", "SYSTEM"));
        assertFalse(acs.canManageNotifications("PAT-1", "PATIENT"));
        assertFalse(acs.canManageNotifications("", "SYSTEM"));
    }
}
