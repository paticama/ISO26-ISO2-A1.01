package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;

import java.time.LocalDate;

/**
 * Step 3 of UC-PHY-03: filters of the physician's order list. Null fields do not filter; dates are inclusive and
 * refer to the day the order was prescribed (UTC).
 */
public record OrderFilterDTO(
        OrderStatus status,
        LocalDate from,
        LocalDate to,
        String patientId,
        ModalityType modality,
        PriorityLevel priority
) {
    public static OrderFilterDTO none() {
        return new OrderFilterDTO(null, null, null, null, null, null);
    }
}
