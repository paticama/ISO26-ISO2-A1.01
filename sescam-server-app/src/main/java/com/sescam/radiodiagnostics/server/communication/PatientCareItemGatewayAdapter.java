package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.admissions.AppointmentSummaryDTO;
import com.sescam.radiodiagnostics.common.admissions.BookingException;
import com.sescam.radiodiagnostics.common.admissions.PatientAppointmentService;
import com.sescam.radiodiagnostics.common.communication.LinkableItemDTO;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientCareItemGateway;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryException;
import com.sescam.radiodiagnostics.common.diagnostics.DiagnosticHistoryFilterDTO;
import com.sescam.radiodiagnostics.common.diagnostics.PatientHistoryService;
import com.sescam.radiodiagnostics.common.diagnostics.PatientProcedureHistoryDTO;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Adapter of C8's {@link PatientCareItemGateway} over the patient services of C5 (appointments) and C7 (procedure
 * history).
 *
 * <p>C5 lists appointments from today on (UC-PAT-01), so past appointments are not linkable until C5 offers a
 * past list; past procedures come from C7's history. The calls are audited by C5/C7 as patient reads. If one
 * module refuses or fails with its own business exception, the items of the other one are still offered.
 */
public class PatientCareItemGatewayAdapter implements PatientCareItemGateway {

    private static final String PATIENT_ROLE = "PATIENT";

    private final PatientAppointmentService appointments;
    private final PatientHistoryService history;
    private final ZoneId zone;

    public PatientCareItemGatewayAdapter(PatientAppointmentService appointments, PatientHistoryService history,
                                         ZoneId zone) {
        this.appointments = Objects.requireNonNull(appointments);
        this.history = Objects.requireNonNull(history);
        this.zone = Objects.requireNonNull(zone);
    }

    @Override
    public List<LinkableItemDTO> listRecentItems(String patientId) {
        if (patientId == null || patientId.isBlank()) {
            return List.of();
        }
        List<LinkableItemDTO> items = new ArrayList<>();
        items.addAll(appointmentItems(patientId));
        items.addAll(procedureItems(patientId));
        items.sort(Comparator.comparing(LinkableItemDTO::date).reversed());
        return List.copyOf(items);
    }

    /**
     * The item if the patient's own lists contain it. The patient can link only what the form offers; a missing
     * item and another patient's item both give empty (A3).
     */
    @Override
    public Optional<LinkableItemDTO> findPatientItem(String patientId, LinkedItemType type, String itemId) {
        if (type == null || itemId == null || itemId.isBlank()) {
            return Optional.empty();
        }
        String wanted = itemId.trim();
        return listRecentItems(patientId).stream()
                .filter(i -> i.type() == type && i.itemId().equals(wanted))
                .findFirst();
    }

    private List<LinkableItemDTO> appointmentItems(String patientId) {
        List<AppointmentSummaryDTO> found;
        try {
            found = appointments.listMyAppointments(patientId, PATIENT_ROLE);
        } catch (BookingException ex) {
            return List.of();
        }
        List<LinkableItemDTO> result = new ArrayList<>();
        for (AppointmentSummaryDTO a : found == null ? List.<AppointmentSummaryDTO>of() : found) {
            if (a != null && a.bookingId() != null && a.scheduledStart() != null) {
                result.add(new LinkableItemDTO(LinkedItemType.APPOINTMENT, a.bookingId(),
                        a.scheduledStart().toLocalDate(), label(a.examTypeName(), "Appointment")));
            }
        }
        return result;
    }

    private List<LinkableItemDTO> procedureItems(String patientId) {
        List<PatientProcedureHistoryDTO> found;
        try {
            found = history.listMyHistory(new DiagnosticHistoryFilterDTO(null, null, null), patientId,
                    PATIENT_ROLE).items();
        } catch (DiagnosticHistoryException ex) {
            return List.of();
        }
        List<LinkableItemDTO> result = new ArrayList<>();
        for (PatientProcedureHistoryDTO p : found) {
            if (p != null && p.executionId() != null && p.executedAt() != null) {
                result.add(new LinkableItemDTO(LinkedItemType.PROCEDURE, p.executionId(),
                        p.executedAt().atZone(zone).toLocalDate(), label(p.examTypeName(), "Procedure")));
            }
        }
        return result;
    }

    private static String label(String name, String fallback) {
        return name == null || name.isBlank() ? fallback : name;
    }
}
