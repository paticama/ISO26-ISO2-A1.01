package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(WorklistViewController.class)
class WorklistViewControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BookingApiClient apiClient;

    @Test
    void loadsAndFiltersAuthorizedWorklistAndPassesActorContext() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 1);
        WorklistItemDTO ct = new WorklistItemDTO("WL-1", "BKG-1", "ORD-1", "PAT-1", "CT-1", "CT",
                date.atTime(9, 0), date.atTime(9, 30), BookingStatus.BOOKED);
        WorklistItemDTO mr = new WorklistItemDTO("WL-2", "BKG-2", "ORD-2", "PAT-2", "MR-1", "MR",
                date.atTime(10, 0), date.atTime(10, 30), BookingStatus.BOOKED);
        when(apiClient.listWorklist(eq(date), eq("staff-1"), eq("MEDICAL_STAFF"))).thenReturn(List.of(ct, mr));

        mockMvc.perform(get("/worklist").param("date", date.toString()).param("modality", "ct")
                        .header("X-Actor-Id", "staff-1").header("X-Actor-Role", "MEDICAL_STAFF"))
                .andExpect(status().isOk())
                .andExpect(view().name(WorklistViewController.WORKLIST_VIEW))
                .andExpect(model().attribute("worklistCurrent", true))
                .andExpect(model().attribute("worklist", List.of(ct)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Current worklist")));
        verify(apiClient).listWorklist(date, "staff-1", "MEDICAL_STAFF");
    }

    @Test
    void rejectsInvalidFilterBeforeCallingServer() throws Exception {
        mockMvc.perform(get("/worklist").param("date", "2026-12-01").param("status", "UNKNOWN")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("errors"));
        verifyNoInteractions(apiClient);
    }

    @Test
    void deniesOtherRolesWithoutCallingServer() throws Exception {
        mockMvc.perform(get("/worklist").param("date", "2026-12-01")
                        .header("X-Actor-Id", "patient-1").header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("accessDenied", true));
        verifyNoInteractions(apiClient);
    }
}
