package com.sescam.radiodiagnostics.client.communication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.sescam.radiodiagnostics.client.communication.PatientIncidentApiClient.SubmitIncidentPayload;
import com.sescam.radiodiagnostics.common.communication.IncidentFormDataDTO;
import com.sescam.radiodiagnostics.common.communication.LinkableItemDTO;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PatientIncidentApiClientTest {

    private MockRestServiceServer server;
    private PatientIncidentApiClient client;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = JsonMapper.builder().findAndAddModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
        RestClient.Builder builder = RestClient.builder();
        builder.messageConverters(converters -> converters.stream()
                .filter(MappingJackson2HttpMessageConverter.class::isInstance)
                .map(MappingJackson2HttpMessageConverter.class::cast)
                .forEach(c -> c.setObjectMapper(mapper)));
        server = MockRestServiceServer.bindTo(builder).build();
        client = new PatientIncidentApiClient(builder, mapper, "http://localhost:8080");
    }

    private static PatientIncidentDTO incident() {
        return new PatientIncidentDTO("INC-1", "INC-2026-0001", "PAT-1", PatientIncidentCategory.WAITING_TIME,
                LocalDate.of(2026, 11, 30), "Waited", null, null, PatientIncidentStatus.RECEIVED, null,
                Instant.parse("2026-11-30T10:00:00Z"), Instant.parse("2026-11-30T10:00:00Z"));
    }

    private static SubmitIncidentPayload payload() {
        return new SubmitIncidentPayload(PatientIncidentCategory.SCHEDULING, LocalDate.of(2026, 11, 30), "Late",
                LinkedItemType.APPOINTMENT, "BKG-1", false);
    }

    private IncidentClientException submitFailure() {
        return catchThrowableOfType(IncidentClientException.class, () -> client.submit(payload(), "PAT-1", "PATIENT"));
    }

    @Test
    void formDataReturnsCategoriesAndRecentItems() throws Exception {
        IncidentFormDataDTO data = new IncidentFormDataDTO(List.of(PatientIncidentCategory.FACILITIES),
                List.of(new LinkableItemDTO(LinkedItemType.APPOINTMENT, "BKG-1", LocalDate.of(2026, 11, 1), "Chest CT")));
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents/form-data"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "PAT-1")).andExpect(header("X-Actor-Role", "PATIENT"))
                .andRespond(withSuccess(mapper.writeValueAsString(data), MediaType.APPLICATION_JSON));
        IncidentFormDataDTO result = client.formData("PAT-1", "PATIENT");
        assertThat(result.categories()).containsExactly(PatientIncidentCategory.FACILITIES);
        assertThat(result.recentItems()).hasSize(1);
        server.verify();
    }

    @Test
    void submitSendsBodyAndHeadersWithoutActorInBody() throws Exception {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Actor-Id", "PAT-1")).andExpect(header("X-Actor-Role", "PATIENT"))
                .andExpect(content().json("{\"category\":\"SCHEDULING\",\"occurredOn\":\"2026-11-30\","
                        + "\"description\":\"Late\",\"linkedItemType\":\"APPOINTMENT\",\"linkedItemId\":\"BKG-1\","
                        + "\"emergencyNoticeAcknowledged\":false}", true))
                .andRespond(withStatus(org.springframework.http.HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON).body(mapper.writeValueAsString(incident())));
        PatientIncidentDTO created = client.submit(payload(), "PAT-1", "PATIENT");
        assertThat(created.trackingNumber()).isEqualTo("INC-2026-0001");
        server.verify();
    }

    @Test
    void listMineReturnsIncidents() throws Exception {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents/mine"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "PAT-1"))
                .andRespond(withSuccess(mapper.writeValueAsString(List.of(incident())), MediaType.APPLICATION_JSON));
        assertThat(client.listMine("PAT-1", "PATIENT")).extracting(PatientIncidentDTO::incidentId).containsExactly("INC-1");
    }

    @Test
    void nullActorIsSentAsEmptyHeaders() throws Exception {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents/mine"))
                .andExpect(header("X-Actor-Id", ""))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        assertThat(client.listMine(null, null)).isEmpty();
    }

    @Test
    void status400BecomesInvalidDataWithFields() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"INVALID_INCIDENT_DATA\",\"message\":\"Bad data\",\"invalidFields\":[\"category\",\"description\"]}"));
        IncidentClientException ex = submitFailure();
        assertThat(ex.getKind()).isEqualTo(IncidentClientException.Kind.INVALID_DATA);
        assertThat(ex.getInvalidFields()).containsExactly("category", "description");
        assertThat(ex.getMessage()).isEqualTo("Bad data");
        assertThat(ex.canRetry()).isFalse();
    }

    @Test
    void status403BecomesForbidden() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"ACCESS_DENIED\",\"message\":\"Not a patient\",\"invalidFields\":[]}"));
        IncidentClientException ex = submitFailure();
        assertThat(ex.getKind()).isEqualTo(IncidentClientException.Kind.FORBIDDEN);
        assertThat(ex.canRetry()).isFalse();
    }

    @Test
    void status403WithLinkedItemIdBecomesLinkNotOwned() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"ACCESS_DENIED\",\"message\":\"Not yours\",\"invalidFields\":[\"linkedItemId\"]}"));
        assertThat(submitFailure().getKind()).isEqualTo(IncidentClientException.Kind.LINK_NOT_OWNED);
    }

    @Test
    void status500BecomesFailedAndCanRetry() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR)
                        .contentType(MediaType.APPLICATION_JSON).body("{\"error\":\"X\",\"message\":\"Boom\",\"invalidFields\":[]}"));
        IncidentClientException ex = submitFailure();
        assertThat(ex.getKind()).isEqualTo(IncidentClientException.Kind.FAILED);
        assertThat(ex.canRetry()).isTrue();
    }

    @Test
    void unreadableErrorBodyBecomesFailed() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.BAD_REQUEST).body("<html>oops</html>"));
        assertThat(submitFailure().getKind()).isEqualTo(IncidentClientException.Kind.FAILED);
    }

    @Test
    void emptyErrorBodyBecomesFailed() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.FORBIDDEN));
        assertThat(submitFailure().getKind()).isEqualTo(IncidentClientException.Kind.FAILED);
    }

    @Test
    void connectionFailureBecomesServerUnreachable() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents"))
                .andRespond(request -> { throw new IOException("connection refused"); });
        IncidentClientException ex = submitFailure();
        assertThat(ex.getKind()).isEqualTo(IncidentClientException.Kind.SERVER_UNREACHABLE);
        assertThat(ex.canRetry()).isTrue();
    }

    @Test
    void undecodableSuccessBodyBecomesFailed() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-incidents/mine"))
                .andRespond(withSuccess("not json", MediaType.APPLICATION_JSON));
        IncidentClientException ex = catchThrowableOfType(IncidentClientException.class,
                () -> client.listMine("PAT-1", "PATIENT"));
        assertThat(ex.getKind()).isEqualTo(IncidentClientException.Kind.FAILED);
    }
}
