package com.sescam.radiodiagnostics.client.diagnostics;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryResultDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientDiagnosticReportDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureDetailDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureHistoryDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientReportAvailability;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PatientHistoryApiClientTest {

    private MockRestServiceServer server;
    private PatientHistoryApiClient client;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new ObjectMapper().findAndRegisterModules();
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new PatientHistoryApiClient(builder, mapper, "http://localhost:8080");
    }

    @Test
    void queriesHistoryDetailAndParsesForbiddenError() throws Exception {
        Instant now = Instant.parse("2026-11-30T10:00:00Z");
        DiagnosticHistoryResultDTO history = new DiagnosticHistoryResultDTO(List.of(
                new PatientProcedureHistoryDTO("EXE-1", "ORD-1", "Chest CT", ModalityType.CT,
                        now, "CT-1", PatientReportAvailability.AVAILABLE)), false, null);

        server.expect(requestTo("http://localhost:8080/api/v1/patient/diagnostics?from=2026-11-01&to=2026-11-30&modality=CT"))
                .andExpect(header("X-Actor-Id", "PAT-1"))
                .andRespond(withSuccess(mapper.writeValueAsString(history), MediaType.APPLICATION_JSON));
        assertEquals(1, client.listMyHistory(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                ModalityType.CT, "PAT-1", "PATIENT").items().size());

        server.reset();
        PatientProcedureDetailDTO detail = new PatientProcedureDetailDTO("EXE-1", "ORD-1", "Chest CT",
                ModalityType.CT, now, "CT-1", "dr-1", PatientReportAvailability.AVAILABLE,
                new PatientDiagnosticReportDTO("REP-1", "EXE-1", "Clear", "Normal", "rad-1", now, false, List.of()),
                false, null);
        server.expect(requestTo("http://localhost:8080/api/v1/patient/diagnostics/EXE-1"))
                .andRespond(withSuccess(mapper.writeValueAsString(detail), MediaType.APPLICATION_JSON));
        assertEquals("REP-1", client.getProcedureDetail("EXE-1", "PAT-1", "PATIENT").report().reportId());

        server.reset();
        server.expect(requestTo("http://localhost:8080/api/v1/patient/diagnostics/EXE-2"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                        .body("{\"code\":\"ACCESS_DENIED\",\"message\":\"Not your record\"}"));
        PatientHistoryClientException ex = assertThrows(PatientHistoryClientException.class,
                () -> client.getProcedureDetail("EXE-2", "PAT-1", "PATIENT"));
        assertEquals("ACCESS_DENIED", ex.getCode());
        assertEquals(403, ex.getStatusCode());
        server.verify();
    }
}
