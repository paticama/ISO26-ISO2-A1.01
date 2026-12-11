package com.sescam.radiodiagnostics.server.analytics;

import com.sescam.radiodiagnostics.common.analytics.OperationalMetricsService;
import com.sescam.radiodiagnostics.common.analytics.OrderMetricsDataGateway;
import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;
import com.sescam.radiodiagnostics.orders.repository.OrderRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Integration tests of UC-PHY-06 over the real C4/C5 repositories wired in the server app. */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class OperationalMetricsRestControllerTest {

    private static final String PATH = "/api/v1/analytics/order-metrics";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OperationalMetricsService metricsService;

    @Autowired
    private OrderMetricsDataGateway orderMetricsDataGateway;

    private LocalDate day() {
        return LocalDate.now(ZoneOffset.UTC).minusDays(3);
    }

    private void reportedOrder(String id, String physician) {
        Instant ordered = day().atTime(8, 0).toInstant(ZoneOffset.UTC);
        DiagnosticOrder order = OrderMetricsDataAdapterTest.order(id, physician, ordered);
        order.assignAppointment("BKG-" + id, "SLOT-" + id, LocalDateTime.of(day().plusDays(1), LocalTime.NOON),
                ordered.plusSeconds(600));
        order.recordExecution(true, "done", ordered.plusSeconds(24 * 3600));
        order.recordReport(ordered.plusSeconds(30 * 3600));
        orderRepository.save(order);
    }

    @Test
    @DisplayName("AC1: GET returns the physician's metrics computed from the real order data, and exports them")
    void consultsAndExportsTheMetrics() throws Exception {
        reportedOrder("PHY06-1", "phy-1");
        reportedOrder("PHY06-2", "phy-other");

        mockMvc.perform(get(PATH)
                        .param("fromDate", day().toString())
                        .param("toDate", day().plusDays(2).toString())
                        .param("modality", "ct")
                        .header("X-Actor-Id", "phy-1")
                        .header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.metricsId", startsWith("OPM-")))
                .andExpect(jsonPath("$.dataStatus", is("COMPLETE")))
                .andExpect(jsonPath("$.totalOrders", is(1)))
                .andExpect(jsonPath("$.reportedOrders", is(1)))
                .andExpect(jsonPath("$.prescriptionToExecution.averageHours", is(24.0)))
                .andExpect(jsonPath("$.executionToReport.averageHours", is(6.0)))
                .andExpect(jsonPath("$.prescriptionToReport.averageHours", is(30.0)))
                .andExpect(jsonPath("$.workloadByModality[0].modality", is("CT")))
                .andExpect(jsonPath("$.noData").doesNotExist())
                .andExpect(jsonPath("$.followUpAdherence.available", is(false)));

        mockMvc.perform(get(PATH + "/export")
                        .param("fromDate", day().toString())
                        .param("toDate", day().plusDays(2).toString())
                        .param("format", "json")
                        .header("X-Actor-Id", "phy-1")
                        .header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.format", is("JSON")))
                .andExpect(jsonPath("$.content", containsString("\"totalOrders\":1")));
    }

    @Test
    @DisplayName("AC2 / 3a: no order matches the filters, 200 with the empty state")
    void returnsTheEmptyState() throws Exception {
        mockMvc.perform(get(PATH)
                        .param("fromDate", "2026-01-01")
                        .param("toDate", "2026-01-31")
                        .param("priority", "STAT_URGENT")
                        .param("examTypeCode", "CT-HEAD")
                        .header("X-Actor-Id", "phy-1")
                        .header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataStatus", is("EMPTY")))
                .andExpect(jsonPath("$.statusMessage", startsWith("NO_DATA")));
    }

    @Test
    @DisplayName("Only physicians: 403 for other roles")
    void refusesOtherRoles() throws Exception {
        mockMvc.perform(get(PATH)
                        .param("fromDate", "2026-12-01").param("toDate", "2026-12-07")
                        .header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code", is("UNAUTHORIZED_REPORT_ACCESS")));
    }

    @Test
    @DisplayName("Invalid filters: 400 with the invalid fields")
    void refusesInvalidFilters() throws Exception {
        mockMvc.perform(get(PATH)
                        .param("fromDate", "2026-12-07").param("toDate", "2026-12-01")
                        .header("X-Actor-Id", "phy-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.invalidFields", hasItem("toDate")));

        mockMvc.perform(get(PATH)
                        .param("fromDate", "2026-12-01").param("toDate", "2026-12-07").param("modality", "PET")
                        .header("X-Actor-Id", "phy-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.invalidFields", hasItem("modality")));

        mockMvc.perform(get(PATH)
                        .param("fromDate", "not-a-date").param("toDate", "2026-12-07")
                        .header("X-Actor-Id", "phy-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.invalidFields", hasItem("fromDate")));

        mockMvc.perform(get(PATH + "/export")
                        .param("fromDate", "2026-12-01").param("toDate", "2026-12-07").param("format", "PDF")
                        .header("X-Actor-Id", "phy-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.invalidFields", hasItem("format")));
    }

    @Test
    void wiresTheUseCase() {
        assertThat(metricsService).isNotNull();
        assertThat(orderMetricsDataGateway).isInstanceOf(OrderMetricsDataAdapter.class);
    }
}
