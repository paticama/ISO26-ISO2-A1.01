package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.common.communication.NotificationChannel;
import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
import com.sescam.radiodiagnostics.common.communication.NotificationDeliveryStatus;
import com.sescam.radiodiagnostics.common.communication.NotificationType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(NotificationViewController.class)
class NotificationViewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationApiClient apiClient;

    private static NotificationDTO appointmentNotif() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        return new NotificationDTO(
                "NOTIF-1", "EVT-1", "PAT-1", NotificationType.APPOINTMENT_BOOKED,
                "Appointment booked", "Your diagnostic appointment is scheduled.",
                Map.of(NotificationChannel.PORTAL_INBOX, NotificationDeliveryStatus.SENT,
                        NotificationChannel.EMAIL, NotificationDeliveryStatus.FAILED),
                NotificationDeliveryStatus.FAILED, 1, 3, false, false,
                "BKG-1", null, null, now, now, now, "SMTP timeout");
    }

    private static NotificationDTO reportNotifMissingChannel() {
        Instant now = Instant.parse("2026-12-01T11:00:00Z");
        return new NotificationDTO(
                "NOTIF-2", "EVT-2", "PAT-1", NotificationType.REPORT_AVAILABLE,
                "Diagnostic report available", "Your report is ready in the portal.",
                Map.of(NotificationChannel.PORTAL_INBOX, NotificationDeliveryStatus.SENT),
                NotificationDeliveryStatus.PORTAL_ONLY, 0, 3, true, true,
                null, "REP-1", "EXE-1", now, now, now, null);
    }

    @Test
    void inboxShowsNotificationsAndLinksToAppointmentAndDiagnosticReport() throws Exception {
        when(apiClient.listMyNotifications("PAT-1", "PATIENT"))
                .thenReturn(List.of(appointmentNotif(), reportNotifMissingChannel()));

        mockMvc.perform(get("/notifications")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(view().name(NotificationViewController.INBOX_VIEW))
                .andExpect(content().string(containsString("Appointment booked")))
                .andExpect(content().string(containsString("/appointments/BKG-1")))
                .andExpect(content().string(containsString("/patient/diagnostics/EXE-1")))
                .andExpect(content().string(containsString("Portal only")));
    }

    @Test
    void emptyInboxHandledCleanly() throws Exception {
        when(apiClient.listMyNotifications("PAT-1", "PATIENT")).thenReturn(List.of());
        mockMvc.perform(get("/notifications")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("no notifications")));
    }

    @Test
    void unauthorizedActorDoesNotCallApi() throws Exception {
        mockMvc.perform(get("/notifications")
                        .header("X-Actor-Id", "ADM-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in as a patient")));
        verifyNoInteractions(apiClient);
    }

    @Test
    void detailAndMarkAsReadShowDeliveryBreakdownAndErrors() throws Exception {
        when(apiClient.getNotification("NOTIF-1", "PAT-1", "PATIENT")).thenReturn(appointmentNotif());
        mockMvc.perform(get("/notifications/NOTIF-1")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(view().name(NotificationViewController.DETAIL_VIEW))
                .andExpect(content().string(containsString("SMTP timeout")))
                .andExpect(content().string(containsString("Mark as read")));

        mockMvc.perform(post("/notifications/NOTIF-1/read")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/notifications/NOTIF-1"))
                .andExpect(flash().attributeExists("success"));
        verify(apiClient).markAsRead("NOTIF-1", "PAT-1", "PATIENT");
    }

    @Test
    void channelIssuesRequiresStaffRole() throws Exception {
        when(apiClient.listChannelIssues("ADM-1", "ADMISSIONS_STAFF"))
                .thenReturn(List.of(reportNotifMissingChannel()));

        mockMvc.perform(get("/notifications/channel-issues")
                        .header("X-Actor-Id", "ADM-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(view().name(NotificationViewController.CHANNEL_ISSUES_VIEW))
                .andExpect(content().string(containsString("NOTIF-2")));

        mockMvc.perform(get("/notifications/channel-issues")
                        .header("X-Actor-Id", "PAT-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in as admissions")));
    }
}
