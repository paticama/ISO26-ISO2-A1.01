package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorklistFormTest {

    @Test
    void requiresDateAndRejectsUnknownStatusBeforeRequest() {
        WorklistForm form = new WorklistForm();
        form.setStatus("NOT_A_STATUS");
        Map<String, String> errors = form.validate();

        assertEquals(2, errors.size());
        assertTrue(errors.containsKey("date"));
        assertTrue(errors.containsKey("status"));
    }

    @Test
    void filtersWithinTheReturnedAuthorizedWorklist() {
        WorklistForm form = new WorklistForm();
        form.setDate(LocalDate.of(2026, 12, 1));
        form.setResourceId(" ct-1 ");
        form.setModality("CT");
        form.setStatus("BOOKED");
        WorklistItemDTO matching = new WorklistItemDTO("WL-1", "BKG-1", "ORD-1", "PAT-1", "CT-1", "CT",
                LocalDate.of(2026, 12, 1).atTime(9, 0), LocalDate.of(2026, 12, 1).atTime(9, 30), BookingStatus.BOOKED);
        WorklistItemDTO otherResource = new WorklistItemDTO("WL-2", "BKG-2", "ORD-2", "PAT-2", "MR-1", "MR",
                LocalDate.of(2026, 12, 1).atTime(10, 0), LocalDate.of(2026, 12, 1).atTime(10, 30), BookingStatus.BOOKED);

        assertTrue(form.validate().isEmpty());
        assertTrue(form.matches(matching));
        assertFalse(form.matches(otherResource));
    }
}
