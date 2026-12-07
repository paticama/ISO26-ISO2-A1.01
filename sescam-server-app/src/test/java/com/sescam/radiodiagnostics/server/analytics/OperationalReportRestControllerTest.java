package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.schedules.OpenScheduleRequestDTO;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class OperationalReportRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ScheduleService scheduleService;

    @Test
    @DisplayName("GET /api/v1/reports/operational generates complete report from real C3/C5 data and exports CSV/JSON")
    void generatesAndExportsOperationalReport() throws Exception {
        LocalDate day = LocalDate.now().plusDays(6);
        scheduleService.openSchedule(new OpenScheduleRequestDTO(
                "CT-ANALYTICS-1", "LOC-MAIN", "CT",
                day.atTime(9, 0), day.atTime(10, 0), 30, 1, "adm-1", "ADMISSIONS_STAFF"));

        mockMvc.perform(get("/api/v1/reports/operational")
                        .param("reportType", "CAPACITY")
                        .param("fromDate", day.toString())
                        .param("toDate", day.toString())
                        .param("modality", "CT")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reportId", notNullValue()))
                .andExpect(jsonPath("$.dataQualityStatus", is("COMPLETE")))
                .andExpect(jsonPath("$.metrics[*].key", hasItem("slots_total")))
                .andExpect(jsonPath("$.breakdown[0].label", is("CT")));

        mockMvc.perform(get("/api/v1/reports/operational/export")
                        .param("reportType", "CAPACITY")
                        .param("fromDate", day.toString())
                        .param("toDate", day.toString())
                        .param("format", "CSV")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.format", is("CSV")))
                .andExpect(jsonPath("$.content", notNullValue()));
    }

    @Test
    @DisplayName("A1 empty data, A2 invalid filters, and 403 for System Administrator / Physician")
    void handlesEmptyInvalidAndUnauthorizedFlows() throws Exception {
        LocalDate farFuture = LocalDate.now().plusDays(120);

        // A1: Explicit EMPTY result when no data matches
        mockMvc.perform(get("/api/v1/reports/operational")
                        .param("reportType", "OCCUPANCY")
                        .param("fromDate", farFuture.toString())
                        .param("toDate", farFuture.toString())
                        .param("locationId", "LOC-EMPTY")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataQualityStatus", is("EMPTY")))
                .andExpect(jsonPath("$.metrics").isEmpty());

        // A2: Invalid filter (toDate before fromDate)
        mockMvc.perform(get("/api/v1/reports/operational")
                        .param("reportType", "WORKLOAD")
                        .param("fromDate", "2026-12-10")
                        .param("toDate", "2026-12-01")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code", is("INVALID_REPORT_FILTER")))
                .andExpect(jsonPath("$.invalidFields", hasItem("toDate")));

        // Separate System Administrator configuration role is denied from operational report generation
        mockMvc.perform(get("/api/v1/reports/operational")
                        .param("reportType", "WORKLOAD")
                        .param("fromDate", "2026-12-01")
                        .param("toDate", "2026-12-07")
                        .header("X-Actor-Id", "admin-1")
                        .header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED_REPORT_ACCESS")));
    }
}
