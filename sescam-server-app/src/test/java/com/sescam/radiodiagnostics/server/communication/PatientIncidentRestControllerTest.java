package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.ExecutionStatus;
import com.sescam.radiodiagnostics.diagnostics.domain.ProcedureExecution;
import com.sescam.radiodiagnostics.diagnostics.repository.ExecutionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class PatientIncidentRestControllerTest {

    private static final String BASE = "/api/v1/patient-incidents";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ExecutionRepository executionRepository;

    @BeforeEach
    void seedProcedures() {
        saveExecution("EXE-DEMO-XR", "PAT-DEMO-1");
        saveExecution("EXE-DEMO-CT", "PAT-DEMO-2");
    }

    private void saveExecution(String executionId, String patientId) {
        Instant t = Instant.now().minusSeconds(86_400);
        executionRepository.save(new ProcedureExecution(
                executionId, "ORD-" + executionId, patientId, "Chest CT", ModalityType.CT,
                t.minusSeconds(1200), t, "CT-1", null, null, 120.0, 10.0, null,
                true, ExecutionStatus.EXECUTED_PENDING_REPORT, null, List.of(), "dr-1", t));
    }

    private static String today() {
        return LocalDate.now(ZoneId.of("Europe/Madrid")).toString();
    }

    private static MockHttpServletRequestBuilder postAs(String actor, String role, String body) {
        return post(BASE).header("X-Actor-Id", actor).header("X-Actor-Role", role)
                .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String body(String category, String description, String type, String id) {
        return "{\"category\":\"" + category + "\",\"occurredOn\":\"" + today() + "\",\"description\":\""
                + description + "\""
                + (type == null ? "" : ",\"linkedItemType\":\"" + type + "\",\"linkedItemId\":\"" + id + "\"") + "}";
    }

    @Test
    void submitReturns201WithTrackingNumber() throws Exception {
        mockMvc.perform(postAs("PAT-DEMO-1", "PATIENT", body("WAITING_TIME", "Long wait", "PROCEDURE", "EXE-DEMO-XR")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.trackingNumber", startsWith("INC-")))
                .andExpect(jsonPath("$.status", is("RECEIVED")))
                .andExpect(jsonPath("$.patientId", is("PAT-DEMO-1")))
                .andExpect(jsonPath("$.linkedItemId", is("EXE-DEMO-XR")));
    }

    @Test
    void invalidDataReturns400WithFields() throws Exception {
        mockMvc.perform(postAs("PAT-DEMO-1", "PATIENT", body("CLINICAL_CONCERN", " ", null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("INVALID_INCIDENT_DATA")))
                .andExpect(jsonPath("$.invalidFields", hasItem("description")))
                .andExpect(jsonPath("$.invalidFields", hasItem("emergencyNoticeAcknowledged")));
    }

    @Test
    void otherPatientsItemReturns403WithLinkedItemField() throws Exception {
        mockMvc.perform(postAs("PAT-DEMO-1", "PATIENT", body("FACILITIES", "x", "PROCEDURE", "EXE-DEMO-CT")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", is("ACCESS_DENIED")))
                .andExpect(jsonPath("$.invalidFields[0]", is("linkedItemId")));
    }

    @Test
    void nonPatientReturns403WithEmptyFields() throws Exception {
        mockMvc.perform(postAs("dr-1", "PHYSICIAN", body("FACILITIES", "x", null, null)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", is("ACCESS_DENIED")))
                .andExpect(jsonPath("$.invalidFields", hasSize(0)));
        mockMvc.perform(get(BASE + "/mine"))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownCategoryReturns400() throws Exception {
        mockMvc.perform(postAs("PAT-DEMO-1", "PATIENT", body("NOT_A_CATEGORY", "x", null, null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("INVALID_INCIDENT_DATA")))
                .andExpect(jsonPath("$.invalidFields", hasSize(0)));
    }

    @Test
    void formDataForPatient() throws Exception {
        mockMvc.perform(get(BASE + "/form-data").header("X-Actor-Id", "PAT-DEMO-1").header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories", hasSize(5)))
                .andExpect(jsonPath("$.recentItems[*].itemId", hasItem("EXE-DEMO-XR")));
    }

    @Test
    void mineListsSubmittedIncidents() throws Exception {
        mockMvc.perform(postAs("PAT-DEMO-1", "PATIENT", body("FACILITIES", "Dirty waiting room", null, null)))
                .andExpect(status().isCreated());
        mockMvc.perform(get(BASE + "/mine").header("X-Actor-Id", "PAT-DEMO-1").header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].description", is("Dirty waiting room")));
        mockMvc.perform(get(BASE + "/mine").header("X-Actor-Id", "PAT-DEMO-2").header("X-Actor-Role", "PATIENT"))
                .andExpect(jsonPath("$", hasSize(0)));
    }
}
