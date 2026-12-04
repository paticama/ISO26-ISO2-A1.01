package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.admissions.BookingChangedEvent;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
import com.sescam.radiodiagnostics.common.communication.NotificationService;
import com.sescam.radiodiagnostics.common.diagnostics.ReportAvailabilityEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class NotificationRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private NotificationService notificationService;

    @Test
    void patientCanListReadAndMarkNotificationsWhileOtherPatientsAreDenied() throws Exception {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        NotificationDTO reportNotif = notificationService.handleReportAvailable(
                new ReportAvailabilityEvent("REP-HTTP-1", "EXE-HTTP-1", "ORD-HTTP-1", "PAT-HTTP-1", false, false, now));

        mockMvc.perform(get("/api/v1/notifications/my")
                        .header("X-Actor-Id", "PAT-HTTP-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].notificationId").value(reportNotif.notificationId()))
                .andExpect(jsonPath("$[0].type").value("REPORT_AVAILABLE"))
                .andExpect(jsonPath("$[0].missingContactChannel").value(true));

        mockMvc.perform(get("/api/v1/notifications/my/" + reportNotif.notificationId())
                        .header("X-Actor-Id", "PAT-HTTP-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(false));

        mockMvc.perform(post("/api/v1/notifications/my/" + reportNotif.notificationId() + "/read")
                        .header("X-Actor-Id", "PAT-HTTP-1")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        // Other patient denied
        mockMvc.perform(get("/api/v1/notifications/my/" + reportNotif.notificationId())
                        .header("X-Actor-Id", "PAT-OTHER")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        // Admissions staff can inspect missing-channel issues (A4)
        mockMvc.perform(get("/api/v1/notifications/channel-issues")
                        .header("X-Actor-Id", "ADM-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].missingContactChannel").value(true));
    }

    @Test
    void staffCanTriggerDueReminderDispatchAndRetryEndpoints() throws Exception {
        Instant t0 = Instant.parse("2026-12-01T09:00:00Z");
        LocalDateTime start = LocalDateTime.of(2026, 12, 3, 12, 0);
        notificationService.handleBookingChanged(
                new BookingChangedEvent("BKG-HTTP-1", "ORD-HTTP-1", "PAT-HTTP-2", "SLOT-1",
                        BookingStatus.BOOKED, start, t0),
                null, "Room 3");

        mockMvc.perform(post("/api/v1/notifications/reminders/dispatch")
                        .param("asOf", "2026-12-02T12:00:00Z")
                        .header("X-Actor-Id", "SYS-1")
                        .header("X-Actor-Role", "SYSTEM"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("APPOINTMENT_REMINDER"));

        mockMvc.perform(post("/api/v1/notifications/retry")
                        .param("asOf", "2026-12-02T13:00:00Z")
                        .header("X-Actor-Id", "SYS-1")
                        .header("X-Actor-Role", "SYSTEM"))
                .andExpect(status().isOk());

        // Patient cannot trigger staff reminder dispatch
        mockMvc.perform(post("/api/v1/notifications/reminders/dispatch")
                        .header("X-Actor-Id", "PAT-HTTP-2")
                        .header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }
}
