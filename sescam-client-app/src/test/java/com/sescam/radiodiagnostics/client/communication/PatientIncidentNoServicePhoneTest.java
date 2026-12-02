package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.common.communication.IncidentFormDataDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** UC-PAT-05 A2 without a configured service phone, and a role header with spaces. */
@WebMvcTest(PatientIncidentViewController.class)
@TestPropertySource(properties = {"sescam.client.zone=UTC", "sescam.client.emergency-phone=112",
        "sescam.client.service-phone=  "})
class PatientIncidentNoServicePhoneTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private PatientIncidentApiClient apiClient;

    @Test
    void a2NoticeShowsOnlyTheEmergencyNumberWhenNoServicePhoneIsConfigured() throws Exception {
        when(apiClient.formData("PAT-1", " patient ")).thenReturn(
                new IncidentFormDataDTO(List.of(PatientIncidentCategory.values()), List.of()));

        mockMvc.perform(post("/incidents").header("X-Actor-Id", "PAT-1").header("X-Actor-Role", " patient ")
                        .param("category", "CLINICAL_CONCERN").param("occurredOn", "2020-01-15")
                        .param("description", "Pain after the exam"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"emergency-notice\"")))
                .andExpect(content().string(containsString("112")))
                .andExpect(content().string(not(containsString("radiology service at"))));
        verify(apiClient, never()).submit(any(), anyString(), anyString());
    }
}
