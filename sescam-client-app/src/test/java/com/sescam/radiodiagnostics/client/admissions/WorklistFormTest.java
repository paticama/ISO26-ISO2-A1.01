package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorklistFormTest {

    @Test
    void requiresDateAndRejectsUnknownOperationalStatusBeforeRequest() {
        WorklistForm form = new WorklistForm();
        form.setStatus("NOT_A_STATUS");
        Map<String, String> errors = form.validate();
        assertEquals(2, errors.size());
        assertTrue(errors.containsKey("date"));
        assertTrue(errors.containsKey("status"));
    }

    @Test
    void filtersByResourceModalityAndOperationalStatus() {
        WorklistForm form = new WorklistForm();
        form.setDate(LocalDate.of(2026, 12, 1));
        form.setResourceId(" ct-1 ");
        form.setModality("CT");
        form.setStatus("ARRIVED");
        WorklistItemDTO matching = item("BKG-1", "CT-1", "CT", BookingStatus.BOOKED, WorklistStatus.ARRIVED);
        WorklistItemDTO otherBookingStatus = item("BKG-2", "CT-1", "CT", BookingStatus.CONFIRMED, WorklistStatus.ARRIVED);
        WorklistItemDTO otherWorklistStatus = item("BKG-3", "CT-1", "CT", BookingStatus.BOOKED, WorklistStatus.SCHEDULED);

        assertTrue(form.validate().isEmpty());
        assertTrue(form.matches(matching));
        assertTrue(form.matches(otherBookingStatus), "booking lifecycle state does not affect the operational status filter");
        assertFalse(form.matches(otherWorklistStatus));
    }

    @Test
    void exposesServerPermittedTransitionsIncludingA3States() {
        assertEquals(List.of(WorklistStatus.ARRIVED, WorklistStatus.EXCEPTION),
                WorklistForm.permittedStatuses(WorklistStatus.SCHEDULED));
        assertEquals(List.of(WorklistStatus.COMPLETED, WorklistStatus.EXCEPTION),
                WorklistForm.permittedStatuses(WorklistStatus.IN_PROGRESS));
        assertTrue(WorklistForm.permittedStatuses(WorklistStatus.COMPLETED).isEmpty());
    }

    private static WorklistItemDTO item(String bookingId, String resourceId, String modality,
                                        BookingStatus bookingStatus, WorklistStatus worklistStatus) {
        LocalDate date = LocalDate.of(2026, 12, 1);
        return new WorklistItemDTO("WL-" + bookingId, bookingId, "ORD-1", "PAT-1", resourceId, modality,
                date.atTime(9, 0), date.atTime(9, 30), bookingStatus, worklistStatus, 1L, List.of());
    }
}
