package com.sescam.radiodiagnostics.orders.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class NoOpFollowUpBookingLookupGatewayTest {

    @Test
    void returnsEmptyBookingOptional() {
        assertTrue(new NoOpFollowUpBookingLookupGateway()
                .findBookingForFollowUp("PAT-1", "SVP-1", "SVP-2026-1")
                .isEmpty());
    }
}
