package com.sescam.radiodiagnostics.common.admissions;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.util.List;
import java.util.Optional;

/** Outbound port to C4 (sescam-orders) for pending diagnostic orders awaiting scheduling. */
public interface PendingOrderGateway {

    List<PendingExamRequestDTO> listPendingOrders();

    Optional<PendingExamRequestDTO> findByOrderId(String orderId);

    /**
     * Read-only lookup of order metadata regardless of scheduling status (for appointment details and notifications).
     * Defaults to {@link #findByOrderId(String)} for stand-in implementations.
     */
    default Optional<PendingExamRequestDTO> findOrderDetailsById(String orderId) {
        return findByOrderId(orderId);
    }

    void markOrderBooked(String orderId);

    void markOrderPending(String orderId);

    /**
     * UC-AAD-03 step 7 (Booking interface): the waitlist passes an eligible request to booking (UC-AAD-05) with the
     * priority it has in the waitlist, which may have been corrected (A3), so the priority context is not lost.
     * The default does nothing, for gateways that cannot store a corrected priority; the order then keeps the
     * priority given by the physician.
     */
    default void transferToBooking(String orderId, PriorityLevel priority) {
        // No-op by default; InMemoryPendingOrderGateway (C5 stand-in for C4) stores the priority.
    }
}
