package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistErrorCode;
import com.sescam.radiodiagnostics.common.admissions.WaitlistIntakeIssueDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistSnapshotDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(WaitlistViewController.class)
class WaitlistViewControllerTest {

    private static final String STAFF = "adm-1";
    private static final String ROLE = "ADMISSIONS_STAFF";

    @Autowired private MockMvc mockMvc;
    @MockitoBean private WaitlistApiClient apiClient;

    private static WaitlistEntryDTO entry(WaitlistStatus status, PriorityLevel priority, Integer position) {
        return new WaitlistEntryDTO("WAIT-ORD-1", "ORD-1", "PAT-1", "CT-HEAD", "Head CT", "CT",
                priority, priority, Instant.parse("2026-11-20T09:00:00Z"), status, position, 1L, List.of());
    }

    @Test
    void showsQueueIncompleteEntriesAndRejectedRequests() throws Exception {
        WaitlistIntakeIssueDTO duplicate = new WaitlistIntakeIssueDTO("ORD-2", "PAT-1",
                WaitlistErrorCode.DUPLICATE_WAITLIST_ENTRY, "WAIT-ORD-1", Instant.parse("2026-12-02T10:00:00Z"));
        WaitlistSnapshotDTO snapshot = new WaitlistSnapshotDTO(
                List.of(entry(WaitlistStatus.WAITING, PriorityLevel.ROUTINE, 1),
                        entry(WaitlistStatus.INCOMPLETE, null, null)), List.of(duplicate));
        when(apiClient.getWaitlist("CT", STAFF, ROLE)).thenReturn(snapshot);

        mockMvc.perform(get("/waitlist").param("modality", "CT")
                        .header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(status().isOk())
                .andExpect(view().name(WaitlistViewController.WAITLIST_VIEW))
                .andExpect(model().attribute("entries", snapshot.entries()))
                .andExpect(content().string(containsString("Priority missing: cannot be promoted")))
                .andExpect(content().string(containsString("already in the waitlist as")))
                .andExpect(content().string(containsString("Confirm")));
        // Intake (POST) first, then the read-only GET.
        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(apiClient);
        inOrder.verify(apiClient).receivePendingRequests(STAFF, ROLE);
        inOrder.verify(apiClient).getWaitlist("CT", STAFF, ROLE);
    }

    @Test
    void roleWithoutPermissionDoesNotCallTheServer() throws Exception {
        mockMvc.perform(get("/waitlist").header("X-Actor-Id", "phy-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("accessDenied", true))
                .andExpect(content().string(containsString("not authorized to manage the waitlist")));
        mockMvc.perform(post("/waitlist/WAIT-ORD-1/confirm").param("expectedVersion", "1")
                        .header("X-Actor-Id", "admin-1").header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(flash().attribute("actionError", "Your role is not permitted to manage the waitlist."));
        verifyNoInteractions(apiClient);
    }

    @Test
    void serverFailureIsShownWithAnEmptyQueue() throws Exception {
        when(apiClient.getWaitlist(any(), any(), any()))
                .thenThrow(new WaitlistClientException("SERVER_UNAVAILABLE", 503, "Admissions server is unreachable."));

        mockMvc.perform(get("/waitlist").header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(status().isOk())
                .andExpect(model().attribute("failureCode", "SERVER_UNAVAILABLE"))
                .andExpect(content().string(containsString("Admissions server is unreachable.")));
    }

    @Test
    void confirmRedirectsBackKeepingTheModalityFilter() throws Exception {
        when(apiClient.confirm("WAIT-ORD-1", 1L, STAFF, ROLE))
                .thenReturn(entry(WaitlistStatus.CONFIRMED, PriorityLevel.ROUTINE, 1));

        mockMvc.perform(post("/waitlist/WAIT-ORD-1/confirm").param("expectedVersion", "1").param("modality", "CT")
                        .header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/waitlist?modality=CT"))
                .andExpect(flash().attribute("actionMessage", "Entry confirmed."));
    }

    @Test
    void correctionIsValidatedBeforeCallingTheServer() throws Exception {
        mockMvc.perform(post("/waitlist/WAIT-ORD-1/priority").param("newPriority", "STAT_URGENT")
                        .param("reason", " ").param("expectedVersion", "1")
                        .header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(redirectedUrl("/waitlist"))
                .andExpect(flash().attribute("actionError", "A priority correction needs a reason."));
        verifyNoInteractions(apiClient);
    }

    @Test
    void validCorrectionIsSentWithPriorityAndReason() throws Exception {
        when(apiClient.correctPriority(any(), any(), any(), any()))
                .thenReturn(entry(WaitlistStatus.WAITING, PriorityLevel.STAT_URGENT, 1));

        mockMvc.perform(post("/waitlist/WAIT-ORD-1/priority").param("newPriority", "STAT_URGENT")
                        .param("reason", "worse").param("expectedVersion", "1")
                        .header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(flash().attribute("actionMessage", "Priority corrected."));
        verify(apiClient).correctPriority("WAIT-ORD-1",
                new WaitlistApiClient.PriorityCorrectionPayload(PriorityLevel.STAT_URGENT, 1L, "worse"), STAFF, ROLE);
    }

    @Test
    void unauthorizedCorrectionFromServerShowsThatTheQueueDidNotChange() throws Exception {
        when(apiClient.correctPriority(any(), any(), any(), any())).thenThrow(
                new WaitlistClientException("UNAUTHORIZED_OPERATION", 403, "Denied."));

        mockMvc.perform(post("/waitlist/WAIT-ORD-1/priority").param("newPriority", "ROUTINE")
                        .param("reason", "r").param("expectedVersion", "1")
                        .header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(flash().attribute("actionError", "Denied. The waitlist was not changed."));
    }

    @Test
    void removalNeedsReasonAndIsSentWhenValid() throws Exception {
        when(apiClient.remove(any(), any(), any(), any()))
                .thenReturn(entry(WaitlistStatus.REMOVED, PriorityLevel.ROUTINE, null));

        mockMvc.perform(post("/waitlist/WAIT-ORD-1/remove").param("reason", "")
                        .param("expectedVersion", "1").header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(flash().attribute("actionError", "A removal needs a reason."));
        mockMvc.perform(post("/waitlist/WAIT-ORD-1/remove").param("reason", "moved").param("modality", "CT")
                        .param("expectedVersion", "1").header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(redirectedUrl("/waitlist?modality=CT"))
                .andExpect(flash().attribute("actionMessage", "Entry removed from the waitlist."));
        verify(apiClient).remove("WAIT-ORD-1", new WaitlistApiClient.RemovalPayload(1L, "moved"), STAFF, ROLE);
    }

    @Test
    void transferShowsLinkToBooking() throws Exception {
        when(apiClient.transferToBooking("WAIT-ORD-1", 2L, STAFF, ROLE))
                .thenReturn(entry(WaitlistStatus.TRANSFERRED_TO_BOOKING, PriorityLevel.ROUTINE, null));

        mockMvc.perform(post("/waitlist/WAIT-ORD-1/transfer").param("expectedVersion", "2")
                        .header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(flash().attribute("transferredOrderId", "ORD-1"))
                .andExpect(flash().attribute("actionMessage", "Request sent to booking with its priority."));
    }

    @Test
    void capacityUnavailableTellsThatTheRequestKeepsWaiting() throws Exception {
        when(apiClient.transferToBooking("WAIT-ORD-1", 2L, STAFF, ROLE)).thenThrow(
                new WaitlistClientException("CAPACITY_UNAVAILABLE", 409, "No capacity for CT yet."));

        mockMvc.perform(post("/waitlist/WAIT-ORD-1/transfer").param("expectedVersion", "2")
                        .header("X-Actor-Id", STAFF).header("X-Actor-Role", ROLE))
                .andExpect(flash().attribute("actionError",
                        "No capacity for CT yet. The request keeps waiting; its position is shown again below."))
                .andExpect(flash().attributeCount(1));
    }

    @Test
    void explainAddsAHintForEachAlternativeFlowCode() {
        assertEquals("m Correct the priority first.",
                WaitlistViewController.explain(new WaitlistClientException("MISSING_PRIORITY", 409, "m")));
        assertEquals("m The waitlist has been reloaded with the current data.",
                WaitlistViewController.explain(new WaitlistClientException("INVALID_REQUEST_STATE", 409, "m")));
        assertEquals("m", WaitlistViewController.explain(new WaitlistClientException(null, 500, "m")));
    }

    @Test
    void clientRoleCheckMirrorsTheServer() {
        assertTrue(WaitlistViewController.canManageWaitlist("a", "ADMISSIONS_STAFF"));
        assertTrue(WaitlistViewController.canManageWaitlist("a", "admissions_staff"));
        assertFalse(WaitlistViewController.canManageWaitlist("a", "receptionist")); // not a standard role (ADR-020)
        assertFalse(WaitlistViewController.canManageWaitlist("a", "PHYSICIAN"));
        assertFalse(WaitlistViewController.canManageWaitlist("a", "SYSTEM_ADMINISTRATOR"));
        assertFalse(WaitlistViewController.canManageWaitlist(" ", "ADMISSIONS_STAFF"));
        assertFalse(WaitlistViewController.canManageWaitlist("a", null));
    }
}
