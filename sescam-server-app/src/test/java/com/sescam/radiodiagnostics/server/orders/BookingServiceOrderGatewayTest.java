package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.admissions.BookingDTO;
import com.sescam.radiodiagnostics.common.admissions.BookingNotFoundException;
import com.sescam.radiodiagnostics.common.admissions.BookingService;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.CancelBookingRequestDTO;
import com.sescam.radiodiagnostics.common.orders.AppointmentReleaseException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class BookingServiceOrderGatewayTest {

    private final BookingService bookingService = mock(BookingService.class);
    private final BookingServiceOrderGateway gateway = new BookingServiceOrderGateway(bookingService);

    @Test
    void cancelsTheBookingAtItsCurrentVersionAsTheOrdersSystem() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 10, 8, 30);
        when(bookingService.getBooking("BK-1", "orders-system", "ADMISSIONS_STAFF")).thenReturn(new BookingDTO(
                "BK-1", "ORD-1", "PAT-1", "MRI", "SLOT-1", "ROOM-MR-1", "LOC-1", start, start.plusMinutes(30),
                BookingStatus.BOOKED, null, 4L, List.of()));

        gateway.releaseAppointment("ORD-1", "BK-1", "Order cancelled by the physician");

        ArgumentCaptor<CancelBookingRequestDTO> request = ArgumentCaptor.forClass(CancelBookingRequestDTO.class);
        verify(bookingService).cancelBooking(request.capture());
        assertThat(request.getValue()).isEqualTo(new CancelBookingRequestDTO("BK-1", 4L,
                "Order cancelled by the physician", "orders-system", "ADMISSIONS_STAFF"));
    }

    @Test
    void aRefusalOfAdmissionsLeavesTheOrderUncancelled() {
        when(bookingService.getBooking("BK-9", "orders-system", "ADMISSIONS_STAFF"))
                .thenThrow(new BookingNotFoundException("Booking BK-9 not found."));

        assertThatThrownBy(() -> gateway.releaseAppointment("ORD-1", "BK-9", "r"))
                .isInstanceOf(AppointmentReleaseException.class)
                .hasMessageContaining("ORD-1").hasMessageContaining("not cancelled")
                .hasCauseInstanceOf(BookingNotFoundException.class);
    }
}
