package com.sescam.radiodiagnostics.client.communication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.sescam.radiodiagnostics.common.communication.NotificationChannel;
import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
import com.sescam.radiodiagnostics.common.communication.NotificationDeliveryStatus;
import com.sescam.radiodiagnostics.common.communication.NotificationType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class NotificationApiClientTest {

    private MockRestServiceServer server;
    private NotificationApiClient client;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = JsonMapper.builder()
                .findAndAddModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
        RestClient.Builder builder = RestClient.builder();
        builder.messageConverters(converters -> converters.stream()
                .filter(MappingJackson2HttpMessageConverter.class::isInstance)
                .map(MappingJackson2HttpMessageConverter.class::cast)
                .forEach(converter -> converter.setObjectMapper(mapper)));
        server = MockRestServiceServer.bindTo(builder).build();
        client = new NotificationApiClient(builder, mapper, "http://localhost:8080");
    }

    private static NotificationDTO sample(boolean read) {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        return new NotificationDTO(
                "NOTIF-1", "EVT-1", "PAT-1", NotificationType.REPORT_AVAILABLE,
                "Diagnostic report available", "Your report is ready in the portal.",
                Map.of(NotificationChannel.PORTAL_INBOX, NotificationDeliveryStatus.SENT),
                NotificationDeliveryStatus.SENT, 1, 3, false, read,
                null, "REP-1", "EXE-1", now, now, now, null);
    }

    @Test
    void listsPatientNotifications() throws Exception {
        server.expect(requestTo("http://localhost:8080/api/v1/notifications/my"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "PAT-1"))
                .andExpect(header("X-Actor-Role", "PATIENT"))
                .andRespond(withSuccess(mapper.writeValueAsString(List.of(sample(false))), MediaType.APPLICATION_JSON));
        assertEquals(1, client.listMyNotifications("PAT-1", "PATIENT").size());
        server.verify();
    }

    @Test
    void getsNotificationAndMarksRead() throws Exception {
        server.expect(requestTo("http://localhost:8080/api/v1/notifications/my/NOTIF-1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(mapper.writeValueAsString(sample(false)), MediaType.APPLICATION_JSON));
        assertEquals("NOTIF-1", client.getNotification("NOTIF-1", "PAT-1", "PATIENT").notificationId());
        server.verify();

        server.reset();
        server.expect(requestTo("http://localhost:8080/api/v1/notifications/my/NOTIF-1/read"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(mapper.writeValueAsString(sample(true)), MediaType.APPLICATION_JSON));
        assertTrue(client.markAsRead("NOTIF-1", "PAT-1", "PATIENT").read());
        server.verify();
    }

    @Test
    void listsChannelIssues() throws Exception {
        server.expect(requestTo("http://localhost:8080/api/v1/notifications/channel-issues"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andRespond(withSuccess(mapper.writeValueAsString(List.of(sample(false))), MediaType.APPLICATION_JSON));
        assertEquals(1, client.listChannelIssues("ADM-1", "ADMISSIONS_STAFF").size());
        server.verify();
    }

    @Test
    void parsesServerErrorsIntoNotificationClientException() {
        server.expect(requestTo("http://localhost:8080/api/v1/notifications/my/NOTIF-99"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"NOTIFICATION_NOT_FOUND\",\"message\":\"Missing\"}"));
        NotificationClientException ex = assertThrows(NotificationClientException.class,
                () -> client.getNotification("NOTIF-99", "PAT-1", "PATIENT"));
        assertEquals("NOTIFICATION_NOT_FOUND", ex.getCode());
        assertEquals(404, ex.getStatus());
        server.verify();
    }
}
