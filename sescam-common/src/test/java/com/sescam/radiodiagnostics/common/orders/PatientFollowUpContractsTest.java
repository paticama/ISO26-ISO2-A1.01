package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineNotFoundException;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineStatus;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PatientFollowUpContractsTest {

    @Test
    void followUpStatusesAndExceptionsExposeExpectedMetadata() {
        assertEquals("Planned", PatientFollowUpStatus.PLANNED.label());
        assertEquals("Pending Booking", PatientFollowUpStatus.PENDING_BOOKING.label());
        assertEquals("Booked", PatientFollowUpStatus.BOOKED.label());
        assertEquals("Completed", PatientFollowUpStatus.COMPLETED.label());
        assertEquals(GuidelineStatus.PUBLISHED, GuidelineStatus.valueOf("PUBLISHED"));

        FollowUpNotFoundException nf = new FollowUpNotFoundException("SVP-1", "Not found");
        assertEquals("SVP-1", nf.getPlanId());
        assertEquals("Not found", nf.getMessage());

        GuidelineNotFoundException gnf = new GuidelineNotFoundException("GL-1", "Missing");
        assertEquals("GL-1", gnf.getGuidelineId());

        UnauthorizedFollowUpAccessException denied = new UnauthorizedFollowUpAccessException("Denied");
        assertEquals("Denied", denied.getMessage());
    }

    @Test
    void detailDtoDefensivelyCopiesNullListsAndCarriesBookingAndGuidelines() {
        LinkedAppointmentDTO booking = new LinkedAppointmentDTO(
                "BKG-1", LocalDateTime.of(2026, 12, 20, 9, 0), "LOC-1", "ROOM-1", BookingStatus.BOOKED);
        ClinicalGuidelineSummaryDTO glSummary = new ClinicalGuidelineSummaryDTO(
                "GL-1", "Pulmonary nodule surveillance", "Nodule Guide", "2.0", LocalDate.of(2026, 10, 1));
        ClinicalGuidelineDTO gl = new ClinicalGuidelineDTO(
                "GL-1", "Pulmonary nodule surveillance", "Nodule Guide", "2.0",
                LocalDate.of(2026, 10, 1), "Informational content", "Does not replace clinical advice.");

        PatientFollowUpDetailDTO emptyLists = new PatientFollowUpDetailDTO(
                "SVP-1", "SVP-2026-1", "Pulmonary nodule surveillance", "XR-CHEST", "Chest X-Ray",
                ModalityType.X_RAY, RecurrenceInterval.SIX_MONTHS, LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 6, 1), PatientFollowUpStatus.BOOKED, null, null, booking, null);
        assertTrue(emptyLists.occurrences().isEmpty());
        assertTrue(emptyLists.guidelines().isEmpty());
        assertEquals("BKG-1", emptyLists.linkedAppointment().bookingId());

        PatientFollowUpDetailDTO populated = new PatientFollowUpDetailDTO(
                "SVP-1", "SVP-2026-1", "Pulmonary nodule surveillance", "XR-CHEST", "Chest X-Ray",
                ModalityType.X_RAY, RecurrenceInterval.SIX_MONTHS, LocalDate.of(2026, 12, 1),
                LocalDate.of(2027, 6, 1), PatientFollowUpStatus.BOOKED, null,
                List.of(new FollowUpOccurrenceDTO(1, LocalDate.of(2027, 6, 1), FollowUpStatus.SCHEDULED)),
                booking, List.of(glSummary));
        assertEquals(1, populated.occurrences().size());
        assertEquals("2.0", populated.guidelines().get(0).version());
        assertEquals("Informational content", gl.content());
    }

    @Test
    void accessControlCanConsultFollowUpsAllowsOnlyPatients() {
        AccessControlService acl = AccessControlService.standardRolesOnly();
        assertTrue(acl.canConsultFollowUps("PAT-1", "PATIENT"));
        assertFalse(acl.canConsultFollowUps("PHY-1", "PHYSICIAN"));
        assertFalse(acl.canConsultFollowUps("ADM-1", "ADMIN"));
        assertFalse(acl.canConsultFollowUps("", "PATIENT"));
    }
}
