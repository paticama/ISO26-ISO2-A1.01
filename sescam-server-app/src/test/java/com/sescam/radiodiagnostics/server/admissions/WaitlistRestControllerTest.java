package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.CorrectPriorityRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistActionRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistErrorCode;
import com.sescam.radiodiagnostics.common.admissions.WaitlistException;
import com.sescam.radiodiagnostics.common.admissions.WaitlistIntakeIssueDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistService;
import com.sescam.radiodiagnostics.common.admissions.WaitlistSnapshotDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WaitlistRestController.class)
@Import(WaitlistExceptionHandler.class)
class WaitlistRestControllerTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private WaitlistService waitlistService;

    private static WaitlistEntryDTO entry(WaitlistStatus status, long version) {
        return new WaitlistEntryDTO("WAIT-ORD-1", "ORD-1", "PAT-1", "CT-HEAD", "Head CT", "CT",
                PriorityLevel.ROUTINE, PriorityLevel.ROUTINE, Instant.parse("2026-11-20T09:00:00Z"),
                status, 1, version, List.of());
    }

    @Test
    void getWaitlistReturnsEntriesAndIntakeIssuesWithActorContext() throws Exception {
        WaitlistIntakeIssueDTO issue = new WaitlistIntakeIssueDTO("ORD-2", "PAT-1",
                WaitlistErrorCode.DUPLICATE_WAITLIST_ENTRY, "WAIT-ORD-1", Instant.parse("2026-12-02T10:00:00Z"));
        when(waitlistService.getWaitlist("CT", "adm-1", "ADMISSIONS_STAFF"))
                .thenReturn(new WaitlistSnapshotDTO(List.of(entry(WaitlistStatus.WAITING, 1L)), List.of(issue)));

        mockMvc.perform(get("/api/v1/waitlist").param("modality", "CT")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.entries[0].entryId").value("WAIT-ORD-1"))
                .andExpect(jsonPath("$.entries[0].queuePosition").value(1))
                .andExpect(jsonPath("$.intakeIssues[0].code").value("DUPLICATE_WAITLIST_ENTRY"))
                .andExpect(jsonPath("$.intakeIssues[0].existingEntryId").value("WAIT-ORD-1"));
    }

    @Test
    void intakeIsAPostAndReturnsHowManyEntriesWereAdded() throws Exception {
        when(waitlistService.receivePendingRequests("adm-1", "ADMISSIONS_STAFF")).thenReturn(2);

        mockMvc.perform(post("/api/v1/waitlist/intake")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.added").value(2));
    }

    @Test
    void confirmPassesEntryVersionAndActor() throws Exception {
        when(waitlistService.confirmEntry(any())).thenReturn(entry(WaitlistStatus.CONFIRMED, 2L));

        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/confirm")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        verify(waitlistService).confirmEntry(
                new WaitlistActionRequestDTO("WAIT-ORD-1", 1L, null, "adm-1", "ADMISSIONS_STAFF"));
    }

    @Test
    void priorityCorrectionPassesNewPriorityAndReason() throws Exception {
        when(waitlistService.correctPriority(any())).thenReturn(entry(WaitlistStatus.WAITING, 2L));

        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/priority-corrections")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newPriority\":\"STAT_URGENT\",\"expectedVersion\":1,\"reason\":\"worse\"}"))
                .andExpect(status().isOk());
        verify(waitlistService).correctPriority(new CorrectPriorityRequestDTO("WAIT-ORD-1",
                PriorityLevel.STAT_URGENT, 1L, "worse", "adm-1", "ADMISSIONS_STAFF"));
    }

    @Test
    void removeAndTransferPassTheirBodies() throws Exception {
        when(waitlistService.removeEntry(any())).thenReturn(entry(WaitlistStatus.REMOVED, 2L));
        when(waitlistService.transferToBooking(any())).thenReturn(entry(WaitlistStatus.TRANSFERRED_TO_BOOKING, 3L));

        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/remove")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":1,\"reason\":\"moved\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REMOVED"));
        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/transfer-to-booking")
                        .header("X-Actor-Id", "adm-1").header("X-Actor-Role", "ADMISSIONS_STAFF")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TRANSFERRED_TO_BOOKING"));

        verify(waitlistService).removeEntry(
                new WaitlistActionRequestDTO("WAIT-ORD-1", 1L, "moved", "adm-1", "ADMISSIONS_STAFF"));
        verify(waitlistService).transferToBooking(
                new WaitlistActionRequestDTO("WAIT-ORD-1", 2L, null, "adm-1", "ADMISSIONS_STAFF"));
    }

    @Test
    void emptyBodiesAreSentAsVersionZeroSoTheServiceDecides() throws Exception {
        when(waitlistService.confirmEntry(any())).thenReturn(entry(WaitlistStatus.CONFIRMED, 2L));
        when(waitlistService.transferToBooking(any())).thenReturn(entry(WaitlistStatus.TRANSFERRED_TO_BOOKING, 3L));
        when(waitlistService.removeEntry(any())).thenThrow(
                new WaitlistException(WaitlistErrorCode.INVALID_WAITLIST_DATA, "A removal needs a reason."));
        when(waitlistService.correctPriority(any())).thenThrow(
                new WaitlistException(WaitlistErrorCode.INVALID_WAITLIST_DATA, "Missing data."));

        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/confirm")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/transfer-to-booking")).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/remove"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_WAITLIST_DATA"));
        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/priority-corrections"))
                .andExpect(status().isBadRequest());

        verify(waitlistService).confirmEntry(new WaitlistActionRequestDTO("WAIT-ORD-1", 0L, null, "", ""));
        verify(waitlistService).correctPriority(
                eq(new CorrectPriorityRequestDTO("WAIT-ORD-1", null, 0L, null, "", "")));
    }

    @Test
    void mapsUnauthorizedOperationToForbidden() throws Exception {
        when(waitlistService.getWaitlist(any(), any(), any())).thenThrow(
                new WaitlistException(WaitlistErrorCode.UNAUTHORIZED_OPERATION, "Denied"));

        mockMvc.perform(get("/api/v1/waitlist").header("X-Actor-Id", "admin-1")
                        .header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED_OPERATION"))
                .andExpect(jsonPath("$.message").value("Denied"));
    }

    @Test
    void mapsCapacityUnavailableToConflict() throws Exception {
        when(waitlistService.transferToBooking(any())).thenThrow(
                new WaitlistException(WaitlistErrorCode.CAPACITY_UNAVAILABLE, "No capacity"));

        mockMvc.perform(post("/api/v1/waitlist/WAIT-ORD-1/transfer-to-booking")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":2}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CAPACITY_UNAVAILABLE"));
    }

    @Test
    void everyErrorCodeHasAnExplicitHttpStatus() {
        assertEquals(HttpStatus.FORBIDDEN, WaitlistExceptionHandler.statusFor(WaitlistErrorCode.UNAUTHORIZED_OPERATION));
        assertEquals(HttpStatus.NOT_FOUND, WaitlistExceptionHandler.statusFor(WaitlistErrorCode.WAITLIST_ENTRY_NOT_FOUND));
        assertEquals(HttpStatus.BAD_REQUEST, WaitlistExceptionHandler.statusFor(WaitlistErrorCode.INVALID_WAITLIST_DATA));
        assertEquals(HttpStatus.CONFLICT, WaitlistExceptionHandler.statusFor(WaitlistErrorCode.DUPLICATE_WAITLIST_ENTRY));
        assertEquals(HttpStatus.CONFLICT, WaitlistExceptionHandler.statusFor(WaitlistErrorCode.MISSING_PRIORITY));
        assertEquals(HttpStatus.CONFLICT, WaitlistExceptionHandler.statusFor(WaitlistErrorCode.INVALID_REQUEST_STATE));
        assertEquals(HttpStatus.CONFLICT, WaitlistExceptionHandler.statusFor(WaitlistErrorCode.CAPACITY_UNAVAILABLE));
    }
}
