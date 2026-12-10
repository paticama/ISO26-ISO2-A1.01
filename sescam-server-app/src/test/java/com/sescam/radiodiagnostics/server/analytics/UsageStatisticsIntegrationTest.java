package com.sescam.radiodiagnostics.server.analytics;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** UC-ADM-05 over the real C1 audit wiring of the server. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class UsageStatisticsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private static String today() {
        return LocalDate.now(ZoneId.of("Europe/Madrid")).toString();
    }

    @Test
    void administratorGetsAnEmptyReportForAPastPeriodWithoutActivity() throws Exception {
        String day = LocalDate.now(ZoneId.of("Europe/Madrid")).minusDays(10).toString();
        mockMvc.perform(get("/api/v1/usage-statistics")
                        .param("reportType", "SYSTEM_ACTIVITY").param("fromDate", day).param("toDate", day)
                        .header("X-Actor-Id", "admin-1").header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataQualityStatus", is("EMPTY")))
                .andExpect(jsonPath("$.metrics.length()", is(0)));
    }

    @Test
    void previousUsageOfTheStatisticsShowsUpInTheNextReport() throws Exception {
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(get("/api/v1/usage-statistics")
                            .param("reportType", "SYSTEM_ACTIVITY").param("fromDate", today()).param("toDate", today())
                            .param("grouping", "ACTION")
                            .header("X-Actor-Id", "admin-1").header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(get("/api/v1/usage-statistics")
                        .param("reportType", "SYSTEM_ACTIVITY").param("fromDate", today()).param("toDate", today())
                        .param("grouping", "ACTION")
                        .header("X-Actor-Id", "admin-1").header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataQualityStatus", is("COMPLETE")))
                .andExpect(jsonPath("$.metrics[0].value", greaterThanOrEqualTo(2.0)))
                .andExpect(jsonPath("$.breakdown[*].group", hasItem("USAGE_STATISTICS_GENERATED")));
    }

    @Test
    void complianceReviewerIsRefused() throws Exception {
        mockMvc.perform(get("/api/v1/usage-statistics")
                        .param("reportType", "SYSTEM_ACTIVITY").param("fromDate", today()).param("toDate", today())
                        .header("X-Actor-Id", "rev-1").header("X-Actor-Role", "COMPLIANCE_REVIEWER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error", is("ACCESS_DENIED")));
    }

    @Test
    void exportReturnsTheCsv() throws Exception {
        mockMvc.perform(get("/api/v1/usage-statistics/export")
                        .param("reportType", "ACCESS_DENIALS").param("fromDate", today()).param("toDate", today())
                        .header("X-Actor-Id", "admin-1").header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.format", is("CSV")))
                .andExpect(jsonPath("$.fileName", is("usage-statistics-" + today() + "-" + today() + ".csv")));
    }
}
