package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.admissions.AppointmentSummaryDTO;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.PatientAppointmentService;
import com.sescam.radiodiagnostics.common.admissions.UnauthorizedBookingAccessException;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.communication.LinkableItemDTO;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryFilterDTO;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryResultDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureHistoryDTO;
import com.sescam.radiodiagnostics.common.diagnostics.UnauthorizedHistoryAccessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class PatientCareItemGatewayAdapterTest {

    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    private PatientAppointmentService appointments;
    private PatientHistoryService history;
    private PatientCareItemGatewayAdapter adapter;

    @BeforeEach
    void setUp() {
        appointments = mock(PatientAppointmentService.class);
        history = mock(PatientHistoryService.class);
        adapter = new PatientCareItemGatewayAdapter(appointments, history, MADRID);
    }

    private static AppointmentSummaryDTO appointment(String id, LocalDateTime start, String name) {
        return new AppointmentSummaryDTO(id, start, start == null ? null : start.plusMinutes(30), name, "CT",
                "LOC-1", "RES-1", BookingStatus.BOOKED);
    }

    private static PatientProcedureHistoryDTO procedure(String id, Instant at, String name) {
        return new PatientProcedureHistoryDTO(id, "ORD-1", name, ModalityType.CT, at, "Room 1", null);
    }

    private void givenAppointments(AppointmentSummaryDTO... items) {
        when(appointments.listMyAppointments("PAT-1", "PATIENT")).thenReturn(List.of(items));
    }

    private void givenProcedures(PatientProcedureHistoryDTO... items) {
        when(history.listMyHistory(any(DiagnosticHistoryFilterDTO.class), eq("PAT-1"), eq("PATIENT")))
                .thenReturn(new DiagnosticHistoryResultDTO(List.of(items), false, null));
    }

    @Test
    void mergesBothKindsSortedByDateDescending() {
        givenAppointments(appointment("BKG-1", LocalDateTime.of(2026, 12, 5, 9, 0), "Chest X-ray"));
        givenProcedures(
                procedure("EXE-1", Instant.parse("2026-11-20T10:00:00Z"), "CT abdomen"),
                procedure("EXE-2", Instant.parse("2026-12-10T10:00:00Z"), "MRI knee"));

        List<LinkableItemDTO> items = adapter.listRecentItems("PAT-1");

        assertThat(items).extracting(LinkableItemDTO::itemId).containsExactly("EXE-2", "BKG-1", "EXE-1");
        assertThat(items.get(1)).isEqualTo(new LinkableItemDTO(LinkedItemType.APPOINTMENT, "BKG-1",
                LocalDate.of(2026, 12, 5), "Chest X-ray"));
        assertThat(items.get(2).type()).isEqualTo(LinkedItemType.PROCEDURE);
        assertThatThrownBy(() -> items.add(items.get(0))).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void labelFallsBackWhenExamNameMissing() {
        givenAppointments(appointment("BKG-1", LocalDateTime.of(2026, 12, 5, 9, 0), null));
        givenProcedures(procedure("EXE-1", Instant.parse("2026-11-20T10:00:00Z"), "  "));

        assertThat(adapter.listRecentItems("PAT-1")).extracting(LinkableItemDTO::label)
                .containsExactly("Appointment", "Procedure");
    }

    @Test
    void skipsEntriesWithoutIdOrDate() {
        givenAppointments(appointment(null, LocalDateTime.of(2026, 12, 5, 9, 0), "a"),
                appointment("BKG-2", null, "b"));
        givenProcedures(procedure(null, Instant.parse("2026-11-20T10:00:00Z"), "c"), procedure("EXE-3", null, "d"));

        assertThat(adapter.listRecentItems("PAT-1")).isEmpty();
    }

    @Test
    void appointmentFailureStillReturnsProcedures() {
        when(appointments.listMyAppointments("PAT-1", "PATIENT"))
                .thenThrow(new UnauthorizedBookingAccessException("denied"));
        givenProcedures(procedure("EXE-1", Instant.parse("2026-11-20T10:00:00Z"), "CT"));

        assertThat(adapter.listRecentItems("PAT-1")).extracting(LinkableItemDTO::itemId).containsExactly("EXE-1");
    }

    @Test
    void historyFailureStillReturnsAppointments() {
        givenAppointments(appointment("BKG-1", LocalDateTime.of(2026, 12, 5, 9, 0), "CT"));
        when(history.listMyHistory(any(), any(), any())).thenThrow(new UnauthorizedHistoryAccessException("denied"));

        assertThat(adapter.listRecentItems("PAT-1")).extracting(LinkableItemDTO::itemId).containsExactly("BKG-1");
    }

    @Test
    void executedAtIsConvertedToMadridDay() {
        givenAppointments();
        givenProcedures(procedure("EXE-1", Instant.parse("2026-11-30T23:30:00Z"), "CT"));

        assertThat(adapter.listRecentItems("PAT-1").get(0).date()).isEqualTo(LocalDate.of(2026, 12, 1));
    }

    @Test
    void blankPatientReturnsEmptyWithoutCallingServices() {
        assertThat(adapter.listRecentItems(null)).isEmpty();
        assertThat(adapter.listRecentItems("  ")).isEmpty();
        assertThat(adapter.findPatientItem(" ", LinkedItemType.APPOINTMENT, "BKG-1")).isEmpty();
        verifyNoInteractions(appointments, history);
    }

    @Test
    void findPatientItemFound() {
        givenAppointments(appointment("BKG-1", LocalDateTime.of(2026, 12, 5, 9, 0), "CT"));
        givenProcedures(procedure("EXE-1", Instant.parse("2026-11-20T10:00:00Z"), "CT"));

        assertThat(adapter.findPatientItem("PAT-1", LinkedItemType.APPOINTMENT, " BKG-1 "))
                .map(LinkableItemDTO::itemId).contains("BKG-1");
        assertThat(adapter.findPatientItem("PAT-1", LinkedItemType.PROCEDURE, "EXE-1")).isPresent();
    }

    @Test
    void findPatientItemEmptyForOtherIdWrongTypeOrBlankInput() {
        givenAppointments(appointment("BKG-1", LocalDateTime.of(2026, 12, 5, 9, 0), "CT"));
        givenProcedures();

        assertThat(adapter.findPatientItem("PAT-1", LinkedItemType.APPOINTMENT, "BKG-OTHER")).isEmpty();
        assertThat(adapter.findPatientItem("PAT-1", LinkedItemType.PROCEDURE, "BKG-1")).isEmpty();
        assertThat(adapter.findPatientItem("PAT-1", LinkedItemType.APPOINTMENT, " ")).isEmpty();
        assertThat(adapter.findPatientItem("PAT-1", LinkedItemType.APPOINTMENT, null)).isEmpty();
        assertThat(adapter.findPatientItem("PAT-1", null, "BKG-1")).isEmpty();
    }

    @Test
    void constructorRejectsNulls() {
        assertThatThrownBy(() -> new PatientCareItemGatewayAdapter(null, history, MADRID))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PatientCareItemGatewayAdapter(appointments, null, MADRID))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new PatientCareItemGatewayAdapter(appointments, history, null))
                .isInstanceOf(NullPointerException.class);
    }
}
