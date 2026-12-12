package com.sescam.radiodiagnostics.common.admissions;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** UC-AAD-03 contracts in sescam-common. */
class WaitlistContractsTest {

    @Test
    void onlyAdmissionsRolesCanManageTheWaitlist() {
        AccessControlService access = AccessControlService.standardRolesOnly();

        assertTrue(access.canManageWaitlist("adm-1", "ADMISSIONS_STAFF"));
        assertFalse(access.canManageWaitlist("rec-1", "RECEPTIONIST")); // not a standard role (ADR-020)
        assertFalse(access.canManageWaitlist("phy-1", "PHYSICIAN"));
        assertFalse(access.canManageWaitlist("admin-1", "SYSTEM_ADMINISTRATOR"));
        assertFalse(access.canManageWaitlist(" ", "ADMISSIONS_STAFF"));
    }

    @Test
    void defaultTransferToBookingDoesNothing() {
        PendingOrderGateway gateway = new PendingOrderGateway() {
            @Override public List<PendingExamRequestDTO> listPendingOrders() { return List.of(); }
            @Override public Optional<PendingExamRequestDTO> findByOrderId(String orderId) { return Optional.empty(); }
            @Override public void markOrderBooked(String orderId) { }
            @Override public void markOrderPending(String orderId) { }
        };

        assertDoesNotThrow(() -> gateway.transferToBooking("ORD-1", PriorityLevel.ROUTINE));
    }

    @Test
    void recordsCopyTheirListsAndAcceptNull() {
        WaitlistEntryDTO entry = new WaitlistEntryDTO("WAIT-1", "ORD-1", "PAT-1", "CT", "CT", "CT",
                PriorityLevel.ROUTINE, PriorityLevel.ROUTINE, Instant.EPOCH, WaitlistStatus.WAITING, 1, 1L, null);
        WaitlistSnapshotDTO snapshot = new WaitlistSnapshotDTO(null, null);

        assertTrue(entry.corrections().isEmpty());
        assertTrue(snapshot.entries().isEmpty());
        assertTrue(snapshot.intakeIssues().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> snapshot.entries().add(entry));
    }

    @Test
    void exceptionKeepsItsCode() {
        WaitlistException ex = new WaitlistException(WaitlistErrorCode.CAPACITY_UNAVAILABLE, "No capacity");

        assertEquals(WaitlistErrorCode.CAPACITY_UNAVAILABLE, ex.getCode());
        assertEquals("No capacity", ex.getMessage());
        assertThrows(NullPointerException.class, () -> new WaitlistException(null, "x"));
    }
}
