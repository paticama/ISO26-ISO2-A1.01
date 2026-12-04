package com.sescam.radiodiagnostics.common.orders;

import java.util.List;

/**
 * An order with its tracking history and assigned appointment (step 3 of UC-PHY-03).
 *
 * @param appointment {@code null} while the order has no active appointment
 * @param history     oldest first
 * @param modifiable  {@code true} while the order has not been executed or cancelled (3a)
 */
public record OrderTrackingDTO(
        OrderResponseDTO order,
        AssignedAppointmentDTO appointment,
        List<OrderHistoryEntryDTO> history,
        boolean modifiable
) {
    public OrderTrackingDTO {
        history = history == null ? List.of() : List.copyOf(history);
    }
}
