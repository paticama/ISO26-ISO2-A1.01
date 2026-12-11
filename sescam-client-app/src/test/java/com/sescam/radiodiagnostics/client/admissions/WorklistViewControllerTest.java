package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(WorklistViewController.class)
class WorklistViewControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private BookingApiClient apiClient;

    @Test
    void loadsAuthorizedMedicalWorklistWithServerRoleAndOperationalStatus() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 1);
        WorklistItemDTO item = item("BKG-1", WorklistStatus.ARRIVED);
        when(apiClient.listWorklist(eq(date), eq(null), eq(null), eq(WorklistStatus.ARRIVED),
                eq("staff-1"), eq("MEDICAL_STAFF"))).thenReturn(List.of(item));

        mockMvc.perform(get("/worklist").param("date", date.toString()).param("status", "ARRIVED")
                        .header("X-Actor-Id", "staff-1").header("X-Actor-Role", "MEDICAL_STAFF"))
                .andExpect(status().isOk())
                .andExpect(view().name(WorklistViewController.WORKLIST_VIEW))
                .andExpect(model().attribute("worklistCurrent", true))
                .andExpect(model().attribute("worklist", List.of(item)))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Operational worklist status")));
        verify(apiClient).listWorklist(date, null, null, WorklistStatus.ARRIVED, "staff-1", "MEDICAL_STAFF");
    }

    @Test
    void deniesRoleNotAcceptedByServerWithoutCallingApi() throws Exception {
        mockMvc.perform(get("/worklist").param("date", "2026-12-01")
                        .header("X-Actor-Id", "patient-1").header("X-Actor-Role", "PATIENT"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("accessDenied", true));
        verifyNoInteractions(apiClient);
    }

    @Test
    void acceptsPhysicianAndTechnicianRoleFamiliesUsedByServer() {
        assertTrue(WorklistViewController.canViewWorklist("staff", "PHYSICIAN"));
        assertTrue(WorklistViewController.canViewWorklist("staff", "RADIOLOGIST"));
        assertTrue(WorklistViewController.canViewWorklist("staff", "RADIOLOGY_TECHNICIAN"));
        assertTrue(WorklistViewController.canViewWorklist("staff", "MEDICAL_STAFF"));
        assertFalse(WorklistViewController.canViewWorklist("staff", "RECEPTIONIST")); // not a standard role (ADR-020)
        assertFalse(WorklistViewController.canUpdateWorklist("staff", "MEDICAL_STAFF"));
        assertTrue(WorklistViewController.canUpdateWorklist("staff", "ADMISSIONS_STAFF"));
    }

    @Test
    void postsVersionedStatusUpdateOnlyForUpdateRole() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 1);
        when(apiClient.updateWorklistStatus("BKG-1", WorklistStatus.ARRIVED, 1L,
                "Patient present", "adm-1", "ADMISSIONS_STAFF")).thenReturn(item("BKG-1", WorklistStatus.ARRIVED));
        when(apiClient.listWorklist(eq(date), eq(null), eq(null), eq(null), eq("adm-1"), eq("ADMISSIONS_STAFF")))
                .thenReturn(List.of(item("BKG-1", WorklistStatus.ARRIVED)));

        mockMvc.perform(post("/worklist/BKG-1/status").param("date", date.toString()).param("status", "ARRIVED")
                        .param("expectedVersion", "1").param("reason", "Patient present")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().is3xxRedirection())
                .andExpect(view().name("redirect:/worklist"))
                .andExpect(model().attribute("date", date.toString()));
        verify(apiClient).updateWorklistStatus("BKG-1", WorklistStatus.ARRIVED, 1L,
                "Patient present", "adm-1", "ADMISSIONS_STAFF");
    }

    @Test
    void rejectsInvalidFilterBeforeCallingServer() throws Exception {
        mockMvc.perform(get("/worklist").param("date", "2026-12-01").param("status", "UNKNOWN")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk()).andExpect(model().attributeExists("errors"));
        verifyNoInteractions(apiClient);
    }

    private static WorklistItemDTO item(String bookingId, WorklistStatus status) {
        LocalDate date = LocalDate.of(2026, 12, 1);
        return new WorklistItemDTO("WL-" + bookingId, bookingId, "ORD-1", "PAT-1", "CT-1", "CT",
                date.atTime(9, 0), date.atTime(9, 30), BookingStatus.BOOKED, status, 1L, List.of());
    }
}
