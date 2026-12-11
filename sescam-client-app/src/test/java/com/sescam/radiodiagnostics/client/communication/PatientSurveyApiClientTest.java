package com.sescam.radiodiagnostics.client.communication;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.sescam.radiodiagnostics.client.communication.PatientSurveyApiClient.SubmitSurveyPayload;
import com.sescam.radiodiagnostics.common.communication.SurveyProcedureDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionnaireDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyResponseDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PatientSurveyApiClientTest {

    private MockRestServiceServer server;
    private PatientSurveyApiClient client;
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
        client = new PatientSurveyApiClient(builder, mapper, "http://localhost:8080");
    }

    @Test
    void listsPendingProceduresWithActorHeaders() throws Exception {
        SurveyProcedureDTO procedure = new SurveyProcedureDTO("EXE-1", Instant.parse("2026-11-30T10:00:00Z"));
        server.expect(requestTo("http://localhost:8080/api/v1/patient-surveys"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "PAT-1")).andExpect(header("X-Actor-Role", "PATIENT"))
                .andRespond(withSuccess(mapper.writeValueAsString(List.of(procedure)), MediaType.APPLICATION_JSON));
        assertThat(client.listPending("PAT-1", "PATIENT")).containsExactly(procedure);
        server.verify();
    }

    @Test
    void loadsQuestionnaireUsingCommonDto() throws Exception {
        SurveyQuestionnaireDTO questionnaire = new SurveyQuestionnaireDTO(
                List.of(new SurveyQuestionDTO("care", "Care quality", true, 1, 5)), 30);
        server.expect(requestTo("http://localhost:8080/api/v1/patient-surveys/EXE-1/questionnaire"))
                .andExpect(header("X-Actor-Id", "PAT-1"))
                .andRespond(withSuccess(mapper.writeValueAsString(questionnaire), MediaType.APPLICATION_JSON));
        assertThat(client.questionnaire("EXE-1", "PAT-1", "PATIENT")).isEqualTo(questionnaire);
        server.verify();
    }

    @Test
    void submitsAnswersWithCommonResponseAndNoActorInBody() throws Exception {
        SubmitSurveyPayload payload = new SubmitSurveyPayload("EXE-1", Map.of("care", 4), "Good care");
        SurveyResponseDTO response = new SurveyResponseDTO("SUR-1", "EXE-1", Instant.parse("2026-12-01T10:00:00Z"));
        server.expect(requestTo("http://localhost:8080/api/v1/patient-surveys"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Actor-Id", "PAT-1")).andExpect(header("X-Actor-Role", "PATIENT"))
                .andExpect(content().json("{\"procedureId\":\"EXE-1\",\"ratings\":{\"care\":4},\"comment\":\"Good care\"}", true))
                .andRespond(withStatus(org.springframework.http.HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON).body(mapper.writeValueAsString(response)));
        assertThat(client.submit(payload, "PAT-1", "PATIENT")).isEqualTo(response);
        server.verify();
    }

    @Test
    void mapsDuplicateAndExpiredSurveyResponses() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-surveys/EXE-1/questionnaire"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.NOT_FOUND)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"SURVEY_NOT_AVAILABLE\",\"message\":\"expired\",\"invalidFields\":[]}"));
        server.expect(requestTo("http://localhost:8080/api/v1/patient-surveys"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.CONFLICT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"SURVEY_ALREADY_SUBMITTED\",\"message\":\"duplicate\",\"invalidFields\":[]}"));
        PatientSurveyClientException unavailable = catchThrowableOfType(PatientSurveyClientException.class,
                () -> client.questionnaire("EXE-1", "PAT-1", "PATIENT"));
        assertThat(unavailable.getKind()).isEqualTo(PatientSurveyClientException.Kind.NOT_AVAILABLE);

        PatientSurveyClientException duplicate = catchThrowableOfType(PatientSurveyClientException.class,
                () -> client.submit(new SubmitSurveyPayload("EXE-1", Map.of("care", 4), null), "PAT-1", "PATIENT"));
        assertThat(duplicate.getKind()).isEqualTo(PatientSurveyClientException.Kind.ALREADY_SUBMITTED);
        assertThat(duplicate.getMessage()).isEqualTo("duplicate");
    }

    @Test
    void invalidAnswersIncludeServerFieldNames() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-surveys"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.BAD_REQUEST)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"INVALID_SURVEY_ANSWERS\",\"message\":\"Required answer missing\","
                                + "\"invalidFields\":[\"ratings.care\"]}"));
        PatientSurveyClientException ex = catchThrowableOfType(PatientSurveyClientException.class,
                () -> client.submit(new SubmitSurveyPayload("EXE-1", Map.of(), null), "PAT-1", "PATIENT"));
        assertThat(ex.getKind()).isEqualTo(PatientSurveyClientException.Kind.INVALID_ANSWERS);
        assertThat(ex.getInvalidFields()).containsExactly("ratings.care");
    }

    @Test
    void connectionFailureIsExplicitlyRetryableByCaller() {
        server.expect(requestTo("http://localhost:8080/api/v1/patient-surveys"))
                .andRespond(request -> { throw new IOException("connection refused"); });
        PatientSurveyClientException ex = catchThrowableOfType(PatientSurveyClientException.class,
                () -> client.listPending("PAT-1", "PATIENT"));
        assertThat(ex.getKind()).isEqualTo(PatientSurveyClientException.Kind.SERVER_UNREACHABLE);
    }
}
