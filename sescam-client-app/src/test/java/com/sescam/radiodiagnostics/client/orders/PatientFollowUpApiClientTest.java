package com.sescam.radiodiagnostics.client.orders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.FollowUpOccurrenceDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.LinkedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpDetailDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpSummaryDTO;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PatientFollowUpApiClientTest {

    private MockRestServiceServer server;
    private PatientFollowUpApiClient client;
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
        client = new PatientFollowUpApiClient(builder, mapper, "http://localhost:8080");
    }

    @Test
    void listsPatientFollowUpsWithHeaders() throws Exception {
        PatientFollowUpSummaryDTO summary = new PatientFollowUpSummaryDTO(
                "SVP-1", "SVP-2026-1", "Pulmonary nodule surveillance", "XR-CHEST", "Chest X-Ray",
                ModalityType.X_RAY, RecurrenceInterval.SIX_MONTHS, LocalDate.of(2027, 6, 1),
                PatientFollowUpStatus.BOOKED, "BKG-1");

        server.expect(requestTo("http://localhost:8080/api/v1/my-follow-ups"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "PAT-1"))
                .andExpect(header("X-Actor-Role", "PATIENT"))
                .andRespond(withSuccess(mapper.writeValueAsString(List.of(summary)), MediaType.APPLICATION_JSON));

        List<PatientFollowUpSummaryDTO> result = client.listMyFollowUps("PAT-1", "PATIENT");
        assertEquals(1, result.size());
        assertEquals("BKG-1", result.get(0).linkedBookingId());
        server.verify();
    }

    @Test
    void loadsFollowUpDetailAndGuideline() throws Exception {
        PatientFollowUpDetailDTO detail = new PatientFollowUpDetailDTO(
                "SVP-1", "SVP-2026-1", "Pulmonary nodule surveillance", "XR-CHEST", "Chest X-Ray",
                ModalityType.X_RAY, RecurrenceInterval.SIX_MONTHS, LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 6, 1), PatientFollowUpStatus.BOOKED, null,
                List.of(new FollowUpOccurrenceDTO(1, LocalDate.of(2027, 6, 1), FollowUpStatus.QUEUED)),
                new LinkedAppointmentDTO("BKG-1", LocalDateTime.of(2027, 6, 1, 9, 0), "LOC-1", "R1", BookingStatus.BOOKED),
                List.of(new ClinicalGuidelineSummaryDTO("GL-PN-2", "Pulmonary nodule surveillance",
                        "Nodule Guide", "2.0", LocalDate.of(2026, 9, 15))));

        server.expect(requestTo("http://localhost:8080/api/v1/my-follow-ups/SVP-1"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(mapper.writeValueAsString(detail), MediaType.APPLICATION_JSON));
        assertEquals("SVP-1", client.getMyFollowUpDetail("SVP-1", "PAT-1", "PATIENT").planId());
        server.verify();

        server.reset();
        ClinicalGuidelineDTO gl = new ClinicalGuidelineDTO(
                "GL-PN-2", "Pulmonary nodule surveillance", "Nodule Guide", "2.0",
                LocalDate.of(2026, 9, 15), "Body content", "Disclaimer");
        server.expect(requestTo("http://localhost:8080/api/v1/my-follow-ups/SVP-1/guidelines/GL-PN-2"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(mapper.writeValueAsString(gl), MediaType.APPLICATION_JSON));
        assertEquals("2.0", client.getGuideline("SVP-1", "GL-PN-2", "PAT-1", "PATIENT").version());
        server.verify();
    }

    @Test
    void parsesServerErrorPayloadIntoClientException() {
        server.expect(requestTo("http://localhost:8080/api/v1/my-follow-ups/SVP-1/guidelines/GL-OLD"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"GUIDELINE_NOT_FOUND\",\"message\":\"Withdrawn\"}"));
        PatientFollowUpClientException ex = assertThrows(PatientFollowUpClientException.class,
                () -> client.getGuideline("SVP-1", "GL-OLD", "PAT-1", "PATIENT"));
        assertEquals("GUIDELINE_NOT_FOUND", ex.getCode());
        assertEquals(404, ex.getStatus());
        server.verify();
    }
}
