package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.client.communication.PatientIncidentApiClient.SubmitIncidentPayload;
import com.sescam.radiodiagnostics.common.communication.IncidentFormDataDTO;
import com.sescam.radiodiagnostics.common.communication.LinkableItemDTO;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(PatientIncidentViewController.class)
@TestPropertySource(properties = {"sescam.client.zone=UTC", "sescam.client.emergency-phone=112",
        "sescam.client.service-phone=+34 900 111 222"})
class PatientIncidentViewControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockitoBean private PatientIncidentApiClient apiClient;

    @BeforeEach
    void stubFormData() {
        when(apiClient.formData("PAT-1", "PATIENT")).thenReturn(new IncidentFormDataDTO(
                List.of(PatientIncidentCategory.values()),
                List.of(new LinkableItemDTO(LinkedItemType.APPOINTMENT, "BKG-1", LocalDate.of(2026, 11, 1), "Chest CT"),
                        new LinkableItemDTO(LinkedItemType.PROCEDURE, "ORD-1", LocalDate.of(2026, 10, 1), "Knee MRI"))));
    }

    private static MockHttpServletRequestBuilder patient(MockHttpServletRequestBuilder builder) {
        return builder.header("X-Actor-Id", "PAT-1").header("X-Actor-Role", "PATIENT");
    }

    private static MockHttpServletRequestBuilder validPost(String category) {
        return patient(post("/incidents")).param("category", category).param("occurredOn", "2020-01-15")
                .param("description", "Waited too long");
    }

    private static PatientIncidentDTO incident(String tracking, String response, PatientIncidentStatus status) {
        return new PatientIncidentDTO("INC-1", tracking, "PAT-1", PatientIncidentCategory.WAITING_TIME,
                LocalDate.of(2026, 11, 30), "Waited", LinkedItemType.APPOINTMENT, "BKG-1", status, response,
                Instant.parse("2026-11-30T10:00:00Z"), Instant.parse("2026-11-30T10:00:00Z"));
    }

    @Test
    void nonPatientIsRefusedOnAllEndpointsAndApiIsNeverCalled() throws Exception {
        mockMvc.perform(get("/incidents/new").header("X-Actor-Id", "STAFF-1").header("X-Actor-Role", "RECEPTIONIST"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in as a patient to report an incident.")))
                .andExpect(content().string(not(containsString("id=\"incident-form\""))));
        mockMvc.perform(post("/incidents").header("X-Actor-Id", "STAFF-1").header("X-Actor-Role", "RECEPTIONIST")
                        .param("category", "FACILITIES").param("occurredOn", "2020-01-15").param("description", "x"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in as a patient to report an incident.")));
        mockMvc.perform(get("/incidents/mine"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Sign in as a patient")));
        verifyNoInteractions(apiClient);
    }

    @Test
    void newFormListsCategoriesAndRecentItems() throws Exception {
        mockMvc.perform(patient(get("/incidents/new")))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientIncidentViewController.NEW_VIEW))
                .andExpect(content().string(containsString("CLINICAL_CONCERN")))
                .andExpect(content().string(containsString("value=\"APPOINTMENT:BKG-1\"")))
                .andExpect(content().string(containsString("Chest CT (2026-11-01)")))
                .andExpect(content().string(containsString("value=\"PROCEDURE:ORD-1\"")))
                .andExpect(content().string(containsString("maxlength=\"2000\"")))
                .andExpect(content().string(not(containsString("id=\"emergency-notice\""))));
    }

    @Test
    void formDataFailureShowsMessageAndFormCannotBeSubmitted() throws Exception {
        when(apiClient.formData("PAT-1", "PATIENT")).thenThrow(new IncidentClientException(
                IncidentClientException.Kind.SERVER_UNREACHABLE, "The server cannot be reached.", List.of()));
        mockMvc.perform(patient(get("/incidents/new")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The server cannot be reached.")))
                .andExpect(content().string(containsString("disabled")));
    }

    @Test
    void mainFlowRedirectsToMineWithTrackingNumber() throws Exception {
        when(apiClient.submit(any(), anyString(), anyString()))
                .thenReturn(incident("INC-2026-0001", null, PatientIncidentStatus.RECEIVED));
        mockMvc.perform(validPost("WAITING_TIME").param("linkedItem", "APPOINTMENT:BKG-1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/incidents/mine"))
                .andExpect(flash().attribute("success", "Incident received. Tracking number: INC-2026-0001"));
        ArgumentCaptor<SubmitIncidentPayload> captor = ArgumentCaptor.forClass(SubmitIncidentPayload.class);
        verify(apiClient).submit(captor.capture(), org.mockito.ArgumentMatchers.eq("PAT-1"),
                org.mockito.ArgumentMatchers.eq("PATIENT"));
        assertThat(captor.getValue().linkedItemType()).isEqualTo(LinkedItemType.APPOINTMENT);
        assertThat(captor.getValue().linkedItemId()).isEqualTo("BKG-1");

        when(apiClient.listMine("PAT-1", "PATIENT")).thenReturn(List.of());
        mockMvc.perform(patient(get("/incidents/mine")).flashAttr("success", "Incident received. Tracking number: INC-2026-0001"))
                .andExpect(content().string(containsString("Incident received. Tracking number: INC-2026-0001")));
    }

    @Test
    void a1InvalidFormIsNotSentAndErrorsAreShownWithTypedData() throws Exception {
        mockMvc.perform(patient(post("/incidents")).param("description", "Kept text").param("occurredOn", "2999-01-01"))
                .andExpect(status().isOk())
                .andExpect(view().name(PatientIncidentViewController.NEW_VIEW))
                .andExpect(content().string(containsString("Choose a category.")))
                .andExpect(content().string(containsString("The date cannot be in the future.")))
                .andExpect(content().string(containsString("Kept text")));
        verify(apiClient, never()).submit(any(), anyString(), anyString());
    }

    @Test
    void a2ClinicalConcernWithoutAcknowledgementShowsNoticeAndIsNotSent() throws Exception {
        mockMvc.perform(validPost("CLINICAL_CONCERN"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"emergency-notice\"")))
                .andExpect(content().string(containsString("This portal is not an emergency channel. For an emergency call")))
                .andExpect(content().string(containsString("112")))
                .andExpect(content().string(containsString("+34 900 111 222")))
                .andExpect(content().string(containsString("I understand that this is not an emergency channel")))
                .andExpect(content().string(containsString("Confirm that you understand")));
        verify(apiClient, never()).submit(any(), anyString(), anyString());
    }

    @Test
    void a2ClinicalConcernWithAcknowledgementIsSent() throws Exception {
        when(apiClient.submit(any(), anyString(), anyString()))
                .thenReturn(incident("INC-2026-0002", null, PatientIncidentStatus.RECEIVED));
        mockMvc.perform(validPost("CLINICAL_CONCERN").param("emergencyNoticeAcknowledged", "true"))
                .andExpect(redirectedUrl("/incidents/mine"));
        ArgumentCaptor<SubmitIncidentPayload> captor = ArgumentCaptor.forClass(SubmitIncidentPayload.class);
        verify(apiClient).submit(captor.capture(), anyString(), anyString());
        assertThat(captor.getValue().emergencyNoticeAcknowledged()).isTrue();
    }

    @Test
    void a3LinkNotOwnedShowsLinkError() throws Exception {
        when(apiClient.submit(any(), anyString(), anyString())).thenThrow(new IncidentClientException(
                IncidentClientException.Kind.LINK_NOT_OWNED, "Not yours", List.of("linkedItemId")));
        mockMvc.perform(validPost("FACILITIES").param("linkedItem", "APPOINTMENT:BKG-9"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("You can only link your own appointments or procedures.")));
    }

    @Test
    void serverInvalidDataFieldsAreShownOnTheirFields() throws Exception {
        when(apiClient.submit(any(), anyString(), anyString())).thenThrow(new IncidentClientException(
                IncidentClientException.Kind.INVALID_DATA, "Incident data is invalid.", List.of("description", "occurredOn")));
        mockMvc.perform(validPost("FACILITIES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Incident data is invalid.")))
                .andExpect(content().string(containsString("This value was not accepted.")));
    }

    @Test
    void serverForbiddenShowsRefusalMessage() throws Exception {
        when(apiClient.submit(any(), anyString(), anyString())).thenThrow(new IncidentClientException(
                IncidentClientException.Kind.FORBIDDEN, "Only patients can report incidents.", List.of()));
        mockMvc.perform(validPost("FACILITIES"))
                .andExpect(content().string(containsString("Only patients can report incidents.")));
    }

    @Test
    void unreachableServerOnSubmitDoesNotClaimNothingWasRecorded() throws Exception {
        when(apiClient.submit(any(), anyString(), anyString())).thenThrow(new IncidentClientException(
                IncidentClientException.Kind.SERVER_UNREACHABLE, "unreachable", List.of()));
        mockMvc.perform(validPost("FACILITIES"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("We could not confirm whether your report was received. "
                        + "Check My incidents before sending it again.")))
                .andExpect(content().string(containsString("href=\"/incidents/mine\"")))
                .andExpect(content().string(containsString("Waited too long")))
                .andExpect(content().string(not(containsString("not recorded"))));
    }

    @Test
    void failedOnSubmitShowsTheSameUncertaintyMessage() throws Exception {
        when(apiClient.submit(any(), anyString(), anyString())).thenThrow(new IncidentClientException(
                IncidentClientException.Kind.FAILED, "boom", List.of()));
        mockMvc.perform(validPost("FACILITIES"))
                .andExpect(content().string(containsString("We could not confirm whether your report was received.")));
    }

    @Test
    void a4ListShowsStatusAndStaffResponseOrPlaceholder() throws Exception {
        when(apiClient.listMine("PAT-1", "PATIENT")).thenReturn(List.of(
                incident("INC-2026-0002", "We reviewed it.", PatientIncidentStatus.CLOSED),
                incident("INC-2026-0001", null, PatientIncidentStatus.IN_REVIEW)));
        mockMvc.perform(patient(get("/incidents/mine")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("INC-2026-0002")))
                .andExpect(content().string(containsString("CLOSED")))
                .andExpect(content().string(containsString("We reviewed it.")))
                .andExpect(content().string(containsString("IN_REVIEW")))
                .andExpect(content().string(containsString("No response yet")))
                .andExpect(content().string(containsString("WAITING_TIME")))
                .andExpect(content().string(containsString("APPOINTMENT BKG-1")));
    }

    @Test
    void emptyListShowsMessage() throws Exception {
        when(apiClient.listMine("PAT-1", "PATIENT")).thenReturn(List.of());
        mockMvc.perform(patient(get("/incidents/mine")))
                .andExpect(content().string(containsString("You have not reported any incidents.")));
    }

    @Test
    void listErrorIsShownAsMessage() throws Exception {
        when(apiClient.listMine("PAT-1", "PATIENT")).thenThrow(new IncidentClientException(
                IncidentClientException.Kind.SERVER_UNREACHABLE, "The server cannot be reached.", List.of()));
        mockMvc.perform(patient(get("/incidents/mine")))
                .andExpect(content().string(containsString("The server cannot be reached.")));
    }
}
