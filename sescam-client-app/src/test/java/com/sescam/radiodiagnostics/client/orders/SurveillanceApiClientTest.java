package com.sescam.radiodiagnostics.client.orders;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.orders.ConstraintType;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SurveillanceApiClientTest {

    private static final String BASE = "http://server";
    private static final String PLANS = BASE + "/api/v1/orders/surveillance-plans";
    private static final SurveillanceApiClient.PlanPayload PAYLOAD = new SurveillanceApiClient.PlanPayload(
            "PAT-1", "XR-CHEST", "Pulmonary nodule surveillance", "6 mm nodule", "Fleischner", "ROUTINE",
            "SIX_MONTHS", 2, "REP-9", null, null, List.of());

    static final String PLAN_JSON = """
            {"planId":"SVP-1","planNumber":"SVP-2026-AB12CD34","patientId":"PAT-1","examTypeCode":"XR-CHEST",
             "examTypeName":"Chest X-ray","modality":"X_RAY","surveillanceProtocol":"Pulmonary nodule surveillance",
             "clinicalIndication":"6 mm nodule","clinicalJustification":"Fleischner","priority":"ROUTINE",
             "recurrenceInterval":"SIX_MONTHS","requiresContrast":false,"consent":null,"overrideApproved":false,
             "overrideJustification":null,"sourceReportId":"REP-9","baselineOrderId":null,"orderedBy":"dr-1",
             "createdAt":"2026-12-02T09:00:00Z","startDate":"2026-12-02",
             "followUps":[{"sequence":1,"dueDate":"2027-06-02","status":"QUEUED"},
                          {"sequence":2,"dueDate":"2027-12-02","status":"QUEUED"}],
             "version":1}
            """;

    private MockRestServiceServer server;
    private SurveillanceApiClient client;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        RestClient.Builder builder = RestClient.builder()
                .messageConverters(c -> c.add(0, new MappingJackson2HttpMessageConverter(mapper)));
        server = MockRestServiceServer.bindTo(builder).build();
        client = new SurveillanceApiClient(builder, mapper, BASE);
    }

    @Test
    void listEligibleExamTypesSendsTheActor() {
        server.expect(requestTo(PLANS + "/eligible-exam-types")).andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Actor-Id", "dr-1")).andExpect(header("X-Actor-Role", "PHYSICIAN"))
                .andRespond(withSuccess("""
                        [{"code":"XR-CHEST","name":"Chest X-ray","modality":"X_RAY","estimatedDurationMinutes":10,
                          "preparationGuide":null,"requiresFasting":false,"requiresContrast":false,
                          "requiresInformedConsent":false,"consentTemplateId":null,"active":true}]
                        """, MediaType.APPLICATION_JSON));

        List<ExamTypeDTO> exams = client.listEligibleExamTypes("dr-1", "PHYSICIAN");

        assertThat(exams).extracting(ExamTypeDTO::code).containsExactly("XR-CHEST");
        server.verify();
    }

    @Test
    void createPlanSendsThePayloadAndReadsTheRoadmap() {
        server.expect(requestTo(PLANS)).andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Actor-Id", "dr-1"))
                .andExpect(jsonPath("$.recurrenceInterval").value("SIX_MONTHS"))
                .andExpect(jsonPath("$.occurrences").value(2))
                .andExpect(jsonPath("$.sourceReportId").value("REP-9"))
                .andRespond(withStatus(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(PLAN_JSON));

        SurveillancePlanDTO plan = client.createPlan(PAYLOAD, "dr-1", "PHYSICIAN");

        assertThat(plan.recurrenceInterval()).isEqualTo(RecurrenceInterval.SIX_MONTHS);
        assertThat(plan.followUps()).extracting(f -> f.dueDate())
                .containsExactly(LocalDate.of(2027, 6, 2), LocalDate.of(2027, 12, 2));
        assertThat(plan.followUps()).allMatch(f -> f.status() == FollowUpStatus.QUEUED);
        server.verify();
    }

    @Test
    void getPlanReadsOnePlan() {
        server.expect(requestTo(PLANS + "/SVP-1")).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(PLAN_JSON, MediaType.APPLICATION_JSON));

        assertThat(client.getPlan("SVP-1", "dr-1", "PHYSICIAN").planNumber()).isEqualTo("SVP-2026-AB12CD34");
    }

    @Test
    void ineligibleExamIsTold3a() {
        server.expect(requestTo(PLANS))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"INELIGIBLE_EXAM_TYPE\",\"message\":\"Not eligible.\",\"examTypeCode\":\"MR-KNEE-C\"}"));

        assertThatThrownBy(() -> client.createPlan(PAYLOAD, "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(SurveillanceClientException.class, ex -> {
                    assertThat(ex.isIneligibleExam()).isTrue();
                    assertThat(ex.isSafetyAlert()).isFalse();
                    assertThat(ex.getMessage()).isEqualTo("Not eligible.");
                });
    }

    @Test
    void safetyAlertCarriesTheConstraints() {
        server.expect(requestTo(PLANS))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY).contentType(MediaType.APPLICATION_JSON).body("""
                        {"error":"SAFETY_ALERT","message":"Incompatible.","constraints":[
                          {"constraintId":"c-1","type":"CONTRAST_ALLERGY","absoluteContraindication":false,
                           "description":"Iodine"}]}
                        """));

        assertThatThrownBy(() -> client.createPlan(PAYLOAD, "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(SurveillanceClientException.class, ex -> {
                    assertThat(ex.isSafetyAlert()).isTrue();
                    assertThat(ex.getConstraints()).singleElement()
                            .satisfies(c -> assertThat(c.type()).isEqualTo(ConstraintType.CONTRAST_ALLERGY));
                    assertThat(ex.canRetry()).isFalse();
                });
    }

    @Test
    void invalidDataCarriesTheFields() {
        server.expect(requestTo(PLANS))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"error\":\"INVALID_DATA\",\"invalidFields\":[\"occurrences\"]}"));

        assertThatThrownBy(() -> client.createPlan(PAYLOAD, "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(SurveillanceClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(SurveillanceClientException.Kind.INVALID_DATA);
                    assertThat(ex.getInvalidFields()).containsExactly("occurrences");
                    assertThat(ex.getMessage()).contains("not valid");
                });
    }

    @Test
    void defaultMessagesWhenTheBodyIsNotJson() {
        server.expect(requestTo(PLANS + "/eligible-exam-types")).andRespond(withStatus(HttpStatus.FORBIDDEN).body("x"));
        assertThatThrownBy(() -> client.listEligibleExamTypes(null, null))
                .isInstanceOfSatisfying(SurveillanceClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(SurveillanceClientException.Kind.FORBIDDEN);
                    assertThat(ex.getMessage()).contains("physicians");
                });

        server.reset();
        server.expect(requestTo(PLANS + "/SVP-X")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> client.getPlan("SVP-X", "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(SurveillanceClientException.class,
                        ex -> assertThat(ex.getKind()).isEqualTo(SurveillanceClientException.Kind.NOT_FOUND));

        server.reset();
        server.expect(requestTo(PLANS)).andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY));
        assertThatThrownBy(() -> client.createPlan(PAYLOAD, "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(SurveillanceClientException.class, ex -> {
                    assertThat(ex.isSafetyAlert()).isTrue();
                    assertThat(ex.getMessage()).contains("safety constraints");
                    assertThat(ex.getConstraints()).isEmpty();
                });

        server.reset();
        server.expect(requestTo(PLANS)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertThatThrownBy(() -> client.createPlan(PAYLOAD, "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(SurveillanceClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(SurveillanceClientException.Kind.FAILED);
                    assertThat(ex.canRetry()).isTrue();
                });
    }

    @Test
    void malformedConstraintsAreIgnored() {
        server.expect(requestTo(PLANS))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"constraints\":[{\"type\":\"NOT_A_TYPE\"}]}"));
        assertThatThrownBy(() -> client.createPlan(PAYLOAD, "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(SurveillanceClientException.class,
                        ex -> assertThat(ex.getConstraints()).isEmpty());
    }

    @Test
    void unreachableServerSaysNothingWasSaved() {
        server.expect(requestTo(PLANS)).andRespond(withException(new java.net.ConnectException("refused")));

        assertThatThrownBy(() -> client.createPlan(PAYLOAD, "dr-1", "PHYSICIAN"))
                .isInstanceOfSatisfying(SurveillanceClientException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(SurveillanceClientException.Kind.SERVER_UNREACHABLE);
                    assertThat(ex.canRetry()).isTrue();
                    assertThat(ex).hasCauseInstanceOf(ResourceAccessException.class);
                });
    }
}
