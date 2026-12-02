package com.sescam.radiodiagnostics.common.orders;

/**
 * 3a of UC-PHY-03: change priority or clinical details of an order that has not been executed. Null or blank fields
 * keep their value; at least one must change.
 *
 * @param expectedVersion version the physician saw (optimistic locking)
 * @param reason          why the order changes; mandatory, it goes to the audit trail
 */
public record UpdateOrderRequestDTO(
        String orderId,
        long expectedVersion,
        PriorityLevel priority,
        String clinicalIndication,
        String clinicalJustification,
        String reason,
        String actorId,
        String actorRole
) {
}
