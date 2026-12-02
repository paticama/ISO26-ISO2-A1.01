package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.orders.ConstraintType;
import com.sescam.radiodiagnostics.common.orders.PatientSafetyGateway;
import com.sescam.radiodiagnostics.common.orders.SafetyConstraintDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillanceEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class SurveillanceRestControllerTest {

    private static final String BASE = "/api/v1/orders/surveillance-plans";
    private static final String DOCTOR = "dr-1";
    private static final String ROLE = "PHYSICIAN";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PatientSafetyGateway safetyGateway;

    @MockitoBean
    private SurveillanceEventPublisher eventPublisher;

    @BeforeEach
    void noConstraints() {
        when(safetyGateway.getActiveConstraints(any())).thenReturn(List.of());
    }

    private static String json(String exam, String interval, int occurrences, String extra) {
        return """
                {
                  "patientId": "PAT-1",
                  "examTypeCode": "%s",
                  "surveillanceProtocol": "Pulmonary nodule surveillance",
                  "clinicalIndication": "6 mm nodule",
                  "clinicalJustification": "Fleischner follow-up",
                  "priority": "ROUTINE",
                  "recurrenceInterval": "%s",
                  "occurrences": %d%s
                }
                """.formatted(exam, interval, occurrences, extra);
    }

    private org.springframework.test.web.servlet.ResultActions create(String body) throws Exception {
        return mockMvc.perform(post(BASE).header("X-Actor-Id", DOCTOR).header("X-Actor-Role", ROLE)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    @DisplayName("GET eligible-exam-types returns only types flagged for surveillance (step 2)")
    void listsEligible() throws Exception {
        mockMvc.perform(get(BASE + "/eligible-exam-types").header("X-Actor-Id", DOCTOR).header("X-Actor-Role", ROLE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].code", hasItem("XR-CHEST")))
                .andExpect(jsonPath("$[*].code", not(hasItem("MR-KNEE-C"))));
    }

    @Test
    @DisplayName("POST creates the plan (201) with its roadmap and queues each follow-up")
    void createsPlan() throws Exception {
        create(json("XR-CHEST", "SIX_MONTHS", 4, ""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.planNumber", startsWith("SVP-")))
                .andExpect(jsonPath("$.followUps", hasSize(4)))
                .andExpect(jsonPath("$.followUps[0].status", is("QUEUED")));
        verify(eventPublisher, times(4)).publishFollowUpQueued(any());
    }

    @Test
    @DisplayName("3a: ineligible examination type is refused with 422 INELIGIBLE_EXAM_TYPE")
    void ineligible() throws Exception {
        create(json("MR-KNEE-C", "SIX_MONTHS", 2, ""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error", is("INELIGIBLE_EXAM_TYPE")))
                .andExpect(jsonPath("$.examTypeCode", is("MR-KNEE-C")));
        verify(eventPublisher, never()).publishFollowUpQueued(any());
    }

    @Test
    @DisplayName("Too many follow-ups (beyond 24 months) is a 400 naming the field")
    void tooManyFollowUps() throws Exception {
        create(json("XR-CHEST", "TWELVE_MONTHS", 3, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.invalidFields[0]", is("occurrences")));
    }

    @Test
    @DisplayName("Unknown recurrence interval is a 400, not a server error")
    void unknownInterval() throws Exception {
        create(json("XR-CHEST", "TWO_MONTHS", 1, ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("INVALID_DATA")));
    }

    @Test
    @DisplayName("Unknown examination type is a 404")
    void unknownExam() throws Exception {
        create(json("XR-OLD", "SIX_MONTHS", 1, "")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Safety alert is a 422 with the constraints; the override with acknowledgement is accepted")
    void safetyAlertAndOverride() throws Exception {
        when(safetyGateway.getActiveConstraints("PAT-1")).thenReturn(List.of(
                new SafetyConstraintDTO("c-1", ConstraintType.CONTRAST_ALLERGY, false, "Iodine allergy")));

        create(json("CT-ABD-C", "SIX_MONTHS", 1, ""))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error", is("SAFETY_ALERT")))
                .andExpect(jsonPath("$.constraints[0].constraintId", is("c-1")));
        create(json("CT-ABD-C", "SIX_MONTHS", 1,
                ", \"overrideJustification\": \"Premedication\", \"acknowledgedConstraintIds\": [\"c-1\"]"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.overrideApproved", is(true)));
    }

    @Test
    @DisplayName("Non-physician roles get 403")
    void forbidden() throws Exception {
        mockMvc.perform(post(BASE).header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON).content(json("XR-CHEST", "SIX_MONTHS", 1, "")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(BASE + "/eligible-exam-types")).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET by id returns the plan to its physician and 404 to anybody else")
    void getPlan() throws Exception {
        String body = create(json("US-ABD", "TWELVE_MONTHS", 2, "")).andReturn().getResponse().getContentAsString();
        String planId = com.jayway.jsonpath.JsonPath.read(body, "$.planId");

        mockMvc.perform(get(BASE + "/" + planId).header("X-Actor-Id", DOCTOR).header("X-Actor-Role", ROLE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.planId", is(planId)));
        mockMvc.perform(get(BASE + "/" + planId).header("X-Actor-Id", "dr-2").header("X-Actor-Role", ROLE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error", is("PLAN_NOT_FOUND")));
    }

    @Test
    @DisplayName("GET upcoming validates the window and lists nothing when no follow-up is due")
    void upcoming() throws Exception {
        create(json("XR-CHEST", "THREE_MONTHS", 1, "")).andExpect(status().isCreated());

        mockMvc.perform(get(BASE + "/upcoming").param("days", "30")
                        .header("X-Actor-Id", DOCTOR).header("X-Actor-Role", ROLE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get(BASE + "/upcoming").param("days", "120")
                        .header("X-Actor-Id", DOCTOR).header("X-Actor-Role", ROLE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mockMvc.perform(get(BASE + "/upcoming").param("days", "400")
                        .header("X-Actor-Id", DOCTOR).header("X-Actor-Role", ROLE))
                .andExpect(status().isBadRequest());
    }
}
