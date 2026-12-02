package com.sescam.radiodiagnostics.orders.internal;

import com.sescam.radiodiagnostics.common.orders.OrderBookingGateway;

/**
 * Stand-in used when C4 runs without admissions (unit tests). The server app wires an adapter over the booking
 * contract of C5 instead.
 */
public class NoOpOrderBookingGateway implements OrderBookingGateway {

    @Override
    public void releaseAppointment(String orderId, String bookingId, String reason) {
        // nothing to release without admissions
    }
}
