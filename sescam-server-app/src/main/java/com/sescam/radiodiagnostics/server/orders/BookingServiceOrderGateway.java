package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.admissions.BookingDTO;
import com.sescam.radiodiagnostics.common.admissions.BookingException;
import com.sescam.radiodiagnostics.common.admissions.BookingService;
import com.sescam.radiodiagnostics.common.admissions.CancelBookingRequestDTO;
import com.sescam.radiodiagnostics.common.orders.AppointmentReleaseException;
import com.sescam.radiodiagnostics.common.orders.OrderBookingGateway;

/**
 * Adapter of the C4 port {@link OrderBookingGateway} over the booking contract of C5: when a physician cancels an
 * order (UC-PHY-03, 3a), admissions cancels its booking and releases the slot. Admissions checks bookings against
 * an admissions role, so the call is made as the orders system, like the patient-eligibility adapter of C5.
 */
public class BookingServiceOrderGateway implements OrderBookingGateway {

    static final String SYSTEM_ACTOR = "orders-system";
    static final String SYSTEM_ROLE = "ADMISSIONS_STAFF";

    private final BookingService bookingService;

    public BookingServiceOrderGateway(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Override
    public void releaseAppointment(String orderId, String bookingId, String reason) {
        try {
            BookingDTO booking = bookingService.getBooking(bookingId, SYSTEM_ACTOR, SYSTEM_ROLE);
            bookingService.cancelBooking(new CancelBookingRequestDTO(bookingId, booking.version(), reason,
                    SYSTEM_ACTOR, SYSTEM_ROLE));
        } catch (BookingException ex) {
            throw new AppointmentReleaseException("Admissions could not release the appointment of order " + orderId
                    + ": " + ex.getMessage() + " The order is not cancelled.", ex);
        }
    }
}
