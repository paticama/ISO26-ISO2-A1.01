package com.sescam.radiodiagnostics.common.orders;

/**
 * 3a of UC-PHY-03: cancel an order that has not been executed, with an explicit rationale (mandatory cancellation
 * audit, FR-PHY-08).
 */
public record CancelOrderRequestDTO(
        String orderId,
        long expectedVersion,
        String reason,
        String actorId,
        String actorRole
) {
}
