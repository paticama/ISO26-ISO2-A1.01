package com.sescam.radiodiagnostics.common.communication;

import java.time.LocalDate;

/**
 * One of the patient's recent appointments or procedures that an incident can be linked to (UC-PAT-05 step 2).
 *
 * @param type   appointment (C5) or procedure (C7)
 * @param itemId {@code bookingId} for an appointment, {@code executionId} for a procedure
 * @param date   day of the appointment or procedure
 * @param label  text shown to the patient, e.g. the examination name
 */
public record LinkableItemDTO(
        LinkedItemType type,
        String itemId,
        LocalDate date,
        String label
) {
}
