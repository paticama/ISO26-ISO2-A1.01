package com.sescam.radiodiagnostics.admissions.domain;

import com.sescam.radiodiagnostics.common.admissions.PendingExamRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistErrorCode;
import com.sescam.radiodiagnostics.common.admissions.WaitlistException;
import com.sescam.radiodiagnostics.common.admissions.WaitlistStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** State machine of the UC-AAD-03 waitlist entry. */
class WaitlistEntryTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");

    private static WaitlistEntry entry(PriorityLevel priority) {
        return WaitlistEntry.fromPendingRequest("WAIT-ORD-1", new PendingExamRequestDTO("ORD-1", "N-1", "PAT-1",
                "CT-HEAD", "Head CT", "CT", priority, Instant.parse("2026-11-20T09:00:00Z")));
    }

    @Test
    void newEntryWithPriorityIsWaitingAndQueued() {
        WaitlistEntry entry = entry(PriorityLevel.ROUTINE);

        assertEquals(WaitlistStatus.WAITING, entry.getStatus());
        assertTrue(entry.isActive());
        assertTrue(entry.isQueued());
        assertEquals(3, entry.toDTO(3).queuePosition());
        assertEquals("CT-HEAD", entry.getExamTypeCode());
        assertEquals("PAT-1", entry.getPatientId());
    }

    @Test
    void newEntryWithoutPriorityIsIncompleteAndHasNoPosition() {
        WaitlistEntry entry = entry(null);

        assertEquals(WaitlistStatus.INCOMPLETE, entry.getStatus());
        assertTrue(entry.isActive());
        assertFalse(entry.isQueued());
        assertNull(entry.toDTO(5).queuePosition());
    }

    @Test
    void fullLifeConfirmThenTransferAddsOneVersionEachTime() {
        WaitlistEntry entry = entry(PriorityLevel.PREFERENTIAL);

        entry.confirm(1L);
        entry.transferToBooking(2L);

        assertEquals(WaitlistStatus.TRANSFERRED_TO_BOOKING, entry.getStatus());
        assertEquals(3L, entry.getVersion());
        assertFalse(entry.isActive());
    }

    @Test
    void finalEntriesCannotChangeAnyMore() {
        WaitlistEntry entry = entry(PriorityLevel.ROUTINE);
        entry.remove(1L);

        assertEquals(WaitlistErrorCode.INVALID_REQUEST_STATE,
                assertThrows(WaitlistException.class, () -> entry.remove(2L)).getCode());
        assertEquals(WaitlistErrorCode.INVALID_REQUEST_STATE, assertThrows(WaitlistException.class,
                () -> entry.correctPriority(PriorityLevel.STAT_URGENT, "r", 2L, "adm-1", NOW)).getCode());
        assertEquals(WaitlistErrorCode.INVALID_REQUEST_STATE,
                assertThrows(WaitlistException.class, () -> entry.confirm(2L)).getCode());
    }

    @Test
    void confirmedEntryCannotBeConfirmedTwice() {
        WaitlistEntry entry = entry(PriorityLevel.ROUTINE);
        entry.confirm(1L);

        assertEquals(WaitlistErrorCode.INVALID_REQUEST_STATE,
                assertThrows(WaitlistException.class, () -> entry.confirm(2L)).getCode());
    }

    @Test
    void correctionKeepsConfirmedStateAndRecordsHistory() {
        WaitlistEntry entry = entry(PriorityLevel.ROUTINE);
        entry.confirm(1L);

        entry.correctPriority(PriorityLevel.STAT_URGENT, "worse", 2L, "adm-1", NOW);

        assertEquals(WaitlistStatus.CONFIRMED, entry.getStatus());
        assertEquals(PriorityLevel.STAT_URGENT, entry.getPriority());
        assertEquals(PriorityLevel.ROUTINE, entry.toDTO(1).originalPriority());
        assertEquals(1, entry.toDTO(1).corrections().size());
    }

    @Test
    void copyIsIndependentOfTheOriginal() {
        WaitlistEntry original = entry(PriorityLevel.ROUTINE);
        original.correctPriority(PriorityLevel.PREFERENTIAL, "first", 1L, "adm-1", NOW);

        WaitlistEntry copy = original.copy();
        copy.correctPriority(PriorityLevel.STAT_URGENT, "second", 2L, "adm-1", NOW);
        copy.confirm(3L);

        assertEquals(WaitlistStatus.WAITING, original.getStatus());
        assertEquals(PriorityLevel.PREFERENTIAL, original.getPriority());
        assertEquals(2L, original.getVersion());
        assertEquals(1, original.toDTO(1).corrections().size());
        assertEquals(2, copy.toDTO(1).corrections().size());
        assertEquals(original.getEntryId(), copy.getEntryId());
    }

    @Test
    void correctionNeedsPriorityAndReason() {
        WaitlistEntry entry = entry(PriorityLevel.ROUTINE);

        assertEquals(WaitlistErrorCode.INVALID_WAITLIST_DATA, assertThrows(WaitlistException.class,
                () -> entry.correctPriority(null, "r", 1L, "adm-1", NOW)).getCode());
        assertEquals(WaitlistErrorCode.INVALID_WAITLIST_DATA, assertThrows(WaitlistException.class,
                () -> entry.correctPriority(PriorityLevel.STAT_URGENT, null, 1L, "adm-1", NOW)).getCode());
    }
}
