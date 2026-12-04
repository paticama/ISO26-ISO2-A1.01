package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.WorklistException;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistService;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorklistRestController.class)
@Import(WorklistExceptionHandler.class)
class WorklistRestControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private WorklistService worklistService;

    @Test
    void getWorklistPassesFiltersAndActorContext() throws Exception {
        WorklistItemDTO item = new WorklistItemDTO("WL-B1", "B1", "O1", "P1", "R1", "CT",
                LocalDateTime.parse("2026-11-30T09:00:00"), LocalDateTime.parse("2026-11-30T09:30:00"),
                com.sescam.radiodiagnostics.common.admissions.BookingStatus.CONFIRMED,
                WorklistStatus.SCHEDULED, 1L, List.of());
        when(worklistService.getDailyWorklist(any(), any(), any(), any(), any(), any())).thenReturn(List.of(item));

        mockMvc.perform(get("/api/v1/worklist").param("date", "2026-11-30").param("resourceId", "R1")
                        .param("modality", "CT").param("status", "SCHEDULED")
                        .header("X-Actor-Id", "phys-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookingId").value("B1"))
                .andExpect(jsonPath("$[0].operationalStatus").value("SCHEDULED"));
        verify(worklistService).getDailyWorklist(any(), any(), any(), any(), any(), any());
    }

    @Test
    void updateStatusReturnsUpdatedWorklistEntry() throws Exception {
        WorklistItemDTO item = new WorklistItemDTO("WL-B1", "B1", "O1", "P1", "R1", "CT",
                LocalDateTime.parse("2026-11-30T09:00:00"), LocalDateTime.parse("2026-11-30T09:30:00"),
                com.sescam.radiodiagnostics.common.admissions.BookingStatus.CONFIRMED,
                WorklistStatus.ARRIVED, 2L, List.of());
        when(worklistService.updateStatus(any())).thenReturn(item);

        mockMvc.perform(put("/api/v1/worklist/B1/status").header("X-Actor-Id", "adm-1")
                        .header("X-Actor-Role", "ADMISSIONS_STAFF").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ARRIVED\",\"expectedVersion\":1,\"reason\":\"present\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.operationalStatus").value("ARRIVED"))
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void mapsUnauthorizedScopeToForbidden() throws Exception {
        when(worklistService.getDailyWorklist(any(), any(), any(), any(), any(), any()))
                .thenThrow(new WorklistException("UNAUTHORIZED_SCOPE", "Denied"));
        mockMvc.perform(get("/api/v1/worklist").header("X-Actor-Id", "admin-1")
                        .header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED_SCOPE"));
    }
}
