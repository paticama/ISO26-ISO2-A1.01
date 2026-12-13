package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.AssignedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleDTO;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleQueryDTO;
import com.sescam.radiodiagnostics.common.orders.OrderFilterDTO;
import com.sescam.radiodiagnostics.common.orders.OrderHistoryEntryDTO;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(OrderTrackingViewController.class)
class OrderTrackingViewControllerTest {

    private static final Instant AT = Instant.parse("2026-11-25T10:15:30Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderTrackingApiClient apiClient;

    private static OrderResponseDTO order(OrderStatus status, PriorityLevel priority, long version) {
        return new OrderResponseDTO("ORD-1", "PHY-2026-AB12CD34", "PAT-1", "MR-BRAIN", "Brain MRI", ModalityType.MRI,
                "headache", "rule out mass", priority, status, false, null, false, null, "dr-1", AT, version);
    }

    private static OrderTrackingDTO tracking(OrderStatus status, PriorityLevel priority, long version,
                                             boolean withAppointment) {
        return new OrderTrackingDTO(order(status, priority, version),
                withAppointment ? new AssignedAppointmentDTO("BK-1", "SLOT-1", LocalDateTime.of(2026, 12, 10, 8, 30))
                        : null,
                List.of(new OrderHistoryEntryDTO(AT, "CREATED", null, OrderStatus.PENDING_SCHEDULING, "dr-1", null),
                        new OrderHistoryEntryDTO(AT, "APPOINTMENT_ASSIGNED", OrderStatus.PENDING_SCHEDULING,
                                OrderStatus.SCHEDULED, "admissions", "Booking BK-1")),
                status == OrderStatus.PENDING_SCHEDULING || status == OrderStatus.SCHEDULED);
    }

    private static final OrderTrackingDTO SCHEDULED = tracking(OrderStatus.SCHEDULED, PriorityLevel.ROUTINE, 3, true);

    @Test
    void listsTheOrdersWithTheFilters() throws Exception {
        when(apiClient.listOrders(any(), eq("dr-1"), eq("PHYSICIAN")))
                .thenReturn(List.of(order(OrderStatus.SCHEDULED, PriorityLevel.ROUTINE, 3)));

        mockMvc.perform(get("/orders/tracking").param("status", "SCHEDULED").param("from", "2026-11-01")
                        .param("patientId", "PAT-1").header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(status().isOk())
                .andExpect(view().name(OrderTrackingViewController.LIST_VIEW))
                .andExpect(content().string(allOf(containsString("PHY-2026-AB12CD34"), containsString("/orders/tracking/ORD-1"),
                        containsString("Brain MRI (MRI)"))));

        ArgumentCaptor<OrderFilterDTO> filter = ArgumentCaptor.forClass(OrderFilterDTO.class);
        verify(apiClient).listOrders(filter.capture(), eq("dr-1"), eq("PHYSICIAN"));
        assertThat(filter.getValue().status()).isEqualTo(OrderStatus.SCHEDULED);
        assertThat(filter.getValue().from()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(filter.getValue().patientId()).isEqualTo("PAT-1");
    }

    @Test
    void unknownFilterValuesAreShownNextToTheirFieldsInsteadOfA400() throws Exception {
        mockMvc.perform(get("/orders/tracking").param("status", "scheduled").param("modality", "FOO")
                        .param("priority", "urgent"))
                .andExpect(status().isOk())
                .andExpect(content().string(allOf(containsString("id=\"status-error\""),
                        containsString("id=\"modality-error\""), containsString("id=\"priority-error\""))));
        verify(apiClient, never()).listOrders(any(), any(), any());
    }

    @Test
    void emptyListAndInvalidFilters() throws Exception {
        when(apiClient.listOrders(any(), any(), any())).thenReturn(List.of());
        mockMvc.perform(get("/orders/tracking")).andExpect(content().string(containsString("id=\"empty\"")));

        mockMvc.perform(get("/orders/tracking").param("from", "2026-12-10").param("to", "2026-12-01"))
                .andExpect(content().string(containsString("id=\"to-error\"")));
        verify(apiClient).listOrders(any(), any(), any());
    }

    @Test
    void listFailuresAreShown() throws Exception {
        when(apiClient.listOrders(any(), any(), any())).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.FORBIDDEN, "Only physicians can manage diagnostic orders."));
        mockMvc.perform(get("/orders/tracking"))
                .andExpect(content().string(allOf(containsString("Only physicians"), not(containsString("id=\"empty\"")))));

        doThrow(new OrderTrackingClientException(OrderTrackingClientException.Kind.INVALID_DATA, "Bad.",
                List.of("from"), null)).when(apiClient).listOrders(any(), any(), any());
        mockMvc.perform(get("/orders/tracking")).andExpect(content().string(containsString("id=\"from-error\"")));
    }

    @Test
    void detailShowsHistoryAppointmentAndTheFormsOfAPendingOrder() throws Exception {
        when(apiClient.getTracking("ORD-1", "dr-1", "PHYSICIAN")).thenReturn(SCHEDULED);

        mockMvc.perform(get("/orders/tracking/ORD-1").header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(view().name(OrderTrackingViewController.DETAIL_VIEW))
                .andExpect(content().string(allOf(
                        containsString("APPOINTMENT_ASSIGNED"), containsString("2026-12-10 08:30 (slot SLOT-1)"),
                        containsString("id=\"modify-form\""), containsString("id=\"cancel-form\""),
                        containsString("value=\"3\""), containsString("will be released in admissions"))));
    }

    @Test
    void anExecutedOrderShowsNoForms() throws Exception {
        when(apiClient.getTracking("ORD-1", "", ""))
                .thenReturn(tracking(OrderStatus.EXECUTED_PENDING_REPORT, PriorityLevel.ROUTINE, 5, true));

        mockMvc.perform(get("/orders/tracking/ORD-1"))
                .andExpect(content().string(allOf(containsString("id=\"not-modifiable\""),
                        not(containsString("id=\"modify-form\"")), not(containsString("id=\"cancel-form\"")))));
    }

    @Test
    void detailOfAnUnknownOrder() throws Exception {
        when(apiClient.getTracking("ORD-9", "", "")).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.NOT_FOUND, "Order ORD-9 not found."));
        mockMvc.perform(get("/orders/tracking/ORD-9"))
                .andExpect(content().string(allOf(containsString("Order ORD-9 not found."),
                        not(containsString("id=\"history\"")))));
    }

    @Test
    void modifiesOnlyWhatChanged() throws Exception {
        when(apiClient.getTracking("ORD-1", "dr-1", "PHYSICIAN")).thenReturn(SCHEDULED);
        when(apiClient.updateOrder(eq("ORD-1"), any(), eq("dr-1"), eq("PHYSICIAN")))
                .thenReturn(tracking(OrderStatus.SCHEDULED, PriorityLevel.STAT_URGENT, 4, true));

        mockMvc.perform(post("/orders/tracking/ORD-1/modify").param("expectedVersion", "3")
                        .param("priority", "STAT_URGENT").param("clinicalIndication", "headache")
                        .param("clinicalJustification", "rule out mass").param("reason", "patient worse")
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(content().string(allOf(containsString("id=\"modified\""), containsString("value=\"4\""))));

        verify(apiClient).updateOrder("ORD-1", new OrderTrackingApiClient.UpdatePayload(3, "STAT_URGENT", null, null,
                "patient worse"), "dr-1", "PHYSICIAN");
    }

    @Test
    void aModificationWithoutReasonOrChangeNeverLeavesTheClient() throws Exception {
        when(apiClient.getTracking("ORD-1", "", "")).thenReturn(SCHEDULED);

        mockMvc.perform(post("/orders/tracking/ORD-1/modify").param("expectedVersion", "3")
                        .param("priority", "STAT_URGENT"))
                .andExpect(content().string(containsString("id=\"modify-reason-error\"")));
        mockMvc.perform(post("/orders/tracking/ORD-1/modify").param("expectedVersion", "3")
                        .param("priority", "ROUTINE").param("reason", "r"))
                .andExpect(content().string(containsString("id=\"priority-error\"")));

        verify(apiClient, never()).updateOrder(any(), any(), any(), any());
    }

    @Test
    void modifyingAnOrderThatNoLongerExists() throws Exception {
        when(apiClient.getTracking("ORD-9", "", "")).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.NOT_FOUND, "Order ORD-9 not found."));
        mockMvc.perform(post("/orders/tracking/ORD-9/modify").param("reason", "r"))
                .andExpect(content().string(containsString("Order ORD-9 not found.")));
        verify(apiClient, never()).updateOrder(any(), any(), any(), any());
    }

    @Test
    void aConcurrentChangeReloadsTheOrder() throws Exception {
        when(apiClient.getTracking("ORD-1", "", "")).thenReturn(SCHEDULED,
                tracking(OrderStatus.EXECUTED_PENDING_REPORT, PriorityLevel.ROUTINE, 5, true));
        when(apiClient.updateOrder(eq("ORD-1"), any(), any(), any())).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.NOT_MODIFIABLE, "Order executed."));

        mockMvc.perform(post("/orders/tracking/ORD-1/modify").param("expectedVersion", "3")
                        .param("priority", "STAT_URGENT").param("reason", "r"))
                .andExpect(content().string(allOf(containsString("Order executed."),
                        containsString("shows its current state"), containsString("EXECUTED_PENDING_REPORT"),
                        containsString("id=\"not-modifiable\""))));
    }

    @Test
    void serverRejectedFieldsAreHighlighted() throws Exception {
        when(apiClient.getTracking("ORD-1", "", "")).thenReturn(SCHEDULED);
        when(apiClient.updateOrder(eq("ORD-1"), any(), any(), any())).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.INVALID_DATA, "Bad.", List.of("reason"), null));

        mockMvc.perform(post("/orders/tracking/ORD-1/modify").param("expectedVersion", "3")
                        .param("priority", "STAT_URGENT").param("reason", "r"))
                .andExpect(content().string(containsString("id=\"modify-reason-error\"")));
    }

    @Test
    void cancelsWithTheRationale() throws Exception {
        when(apiClient.cancelOrder(eq("ORD-1"), any(), eq("dr-1"), eq("PHYSICIAN")))
                .thenReturn(tracking(OrderStatus.CANCELLED, PriorityLevel.ROUTINE, 4, false));

        mockMvc.perform(post("/orders/tracking/ORD-1/cancel").param("expectedVersion", "3")
                        .param("reason", "no longer needed")
                        .header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(content().string(allOf(containsString("id=\"cancelled\""),
                        containsString("No slot assigned yet."), not(containsString("id=\"cancel-form\"")))));

        verify(apiClient).cancelOrder("ORD-1", new OrderTrackingApiClient.CancelPayload(3, "no longer needed"),
                "dr-1", "PHYSICIAN");
    }

    @Test
    void aCancellationWithoutRationaleNeverLeavesTheClient() throws Exception {
        when(apiClient.getTracking("ORD-1", "", "")).thenReturn(SCHEDULED);

        mockMvc.perform(post("/orders/tracking/ORD-1/cancel").param("expectedVersion", "3").param("reason", " "))
                .andExpect(content().string(containsString("id=\"cancel-reason-error\"")));
        verify(apiClient, never()).cancelOrder(any(), any(), any(), any());

        when(apiClient.getTracking("ORD-9", "", "")).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.NOT_FOUND, "Order ORD-9 not found."));
        mockMvc.perform(post("/orders/tracking/ORD-9/cancel"))
                .andExpect(content().string(allOf(containsString("Order ORD-9 not found."),
                        not(containsString("id=\"cancel-reason-error\"")))));
    }

    @Test
    void aRefusedReleaseKeepsTheOrderAndTheRationale() throws Exception {
        when(apiClient.getTracking("ORD-1", "", "")).thenReturn(SCHEDULED);
        when(apiClient.cancelOrder(eq("ORD-1"), any(), any(), any())).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.APPOINTMENT_NOT_RELEASED, "Admissions refused."));

        mockMvc.perform(post("/orders/tracking/ORD-1/cancel").param("expectedVersion", "3")
                        .param("reason", "no longer needed"))
                .andExpect(content().string(allOf(containsString("Admissions refused."),
                        containsString("You can send it again"), containsString("no longer needed"),
                        containsString("id=\"cancel-form\""))));
    }

    @Test
    void aFailedCancellationStillShowsTheMessageWhenTheOrderCannotBeReloaded() throws Exception {
        when(apiClient.getTracking("ORD-1", "", "")).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.SERVER_UNREACHABLE, "Down."));
        when(apiClient.cancelOrder(eq("ORD-1"), any(), any(), any())).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.CONCURRENT_MODIFICATION, "Changed."));

        mockMvc.perform(post("/orders/tracking/ORD-1/cancel").param("expectedVersion", "3").param("reason", "r"))
                .andExpect(content().string(allOf(containsString("Changed."), not(containsString("id=\"history\"")))));
    }

    @Test
    void schedulesShowOneBlockPerDay() throws Exception {
        LocalDate day1 = LocalDate.of(2026, 12, 3);
        LocalDate day2 = LocalDate.of(2026, 12, 4);
        when(apiClient.listExecutionSchedules(any(), eq("dr-1"), eq("PHYSICIAN"))).thenReturn(List.of(
                new ExecutionScheduleDTO(day1, "SCH-1", "ROOM-MR-1", "LOC-1", "MRI", day1.atTime(8, 0),
                        day1.atTime(10, 0), "OPEN", 8, 8, 0),
                new ExecutionScheduleDTO(day2, "SCH-2", "ROOM-MR-2", "LOC-1", "MRI", day2.atTime(8, 0),
                        day2.atTime(10, 0), "OPEN", 8, 3, 5)));

        mockMvc.perform(get("/orders/schedules").param("from", "2026-12-03").param("to", "2026-12-09")
                        .param("modality", "MRI").header("X-Actor-Id", "dr-1").header("X-Actor-Role", "PHYSICIAN"))
                .andExpect(view().name(OrderTrackingViewController.SCHEDULES_VIEW))
                .andExpect(content().string(allOf(containsString("2026-12-03"), containsString("2026-12-04"),
                        containsString("ROOM-MR-2"), containsString("5 / 8"), containsString("class=\"full\""),
                        containsString("08:00–10:00"))));

        verify(apiClient).listExecutionSchedules(new ExecutionScheduleQueryDTO(day1, LocalDate.of(2026, 12, 9),
                "MRI", null), "dr-1", "PHYSICIAN");
    }

    @Test
    void schedulesDefaultToTheNextWeekAndRejectLongRanges() throws Exception {
        when(apiClient.listExecutionSchedules(any(), any(), any())).thenReturn(List.of());
        LocalDate today = LocalDate.now();
        mockMvc.perform(get("/orders/schedules")).andExpect(content().string(containsString("id=\"empty\"")));
        verify(apiClient).listExecutionSchedules(new ExecutionScheduleQueryDTO(today, today.plusDays(6), null, null),
                "", "");

        mockMvc.perform(get("/orders/schedules").param("from", "2026-12-01").param("to", "2026-12-31"))
                .andExpect(content().string(containsString("id=\"to-error\"")));
        verify(apiClient).listExecutionSchedules(any(), any(), any());
    }

    @Test
    void schedulesFailureIsShown() throws Exception {
        when(apiClient.listExecutionSchedules(any(), any(), any())).thenThrow(new OrderTrackingClientException(
                OrderTrackingClientException.Kind.SCHEDULES_UNAVAILABLE, "Schedules unavailable."));
        mockMvc.perform(get("/orders/schedules"))
                .andExpect(content().string(allOf(containsString("Schedules unavailable."),
                        not(containsString("id=\"empty\"")))));
    }
}
