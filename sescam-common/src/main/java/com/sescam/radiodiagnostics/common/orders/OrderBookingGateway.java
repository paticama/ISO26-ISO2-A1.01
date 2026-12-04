package com.sescam.radiodiagnostics.common.orders;

/**
 * Outbound port of C4 to admissions (C5) for UC-PHY-03: frees the appointment slot of an order the physician
 * cancels. Implemented in the server app on top of the booking contract of C5; C4 has a no-op for tests.
 */
public interface OrderBookingGateway {

    /**
     * Cancels the booking of the order and releases its slot.
     *
     * @throws AppointmentReleaseException if admissions refuses to cancel it
     */
    void releaseAppointment(String orderId, String bookingId, String reason);
}
