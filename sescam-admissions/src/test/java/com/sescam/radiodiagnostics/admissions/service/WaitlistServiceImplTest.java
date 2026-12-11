package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.internal.DefaultWaitlistPolicyGateway;
import com.sescam.radiodiagnostics.admissions.internal.InMemoryPendingOrderGateway;
import com.sescam.radiodiagnostics.admissions.repository.InMemoryWaitlistRepository;
import com.sescam.radiodiagnostics.common.admissions.CorrectPriorityRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.PendingExamRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.admissions.WaitlistActionRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistErrorCode;
import com.sescam.radiodiagnostics.common.admissions.WaitlistException;
import com.sescam.radiodiagnostics.common.admissions.WaitlistIntakeIssueDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistSnapshotDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** UC-AAD-03 service tests: one per acceptance criterion and at least one per alternative flow. */
class WaitlistServiceImplTest {

    private static final Instant NOW = Instant.parse("2026-12-02T10:00:00Z");
    private static final String STAFF = "adm-1";
    private static final String STAFF_ROLE = "ADMISSIONS_STAFF";

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private FakePendingOrders orders;
    private FailingWaitlistRepository repository;
    private ScheduleService scheduleService;
    private AuditService audit;
    private WaitlistServiceImpl service;

    @BeforeEach
    void setUp() {
        orders = new FakePendingOrders();
        repository = new FailingWaitlistRepository();
        scheduleService = mock(ScheduleService.class);
        audit = mock(AuditService.class);
        // Real role rules of AccessControlService; only canManageConfiguration is a lambda.
        AccessControlService access = AccessControlService.standardRolesOnly();
        Set<String> ineligiblePatients = Set.of("PAT-BLOCKED");
        service = new WaitlistServiceImpl(repository, orders, patientId -> !ineligiblePatients.contains(patientId),
                scheduleService, new DefaultWaitlistPolicyGateway(), access, audit, clock);
    }

    // --- Main flow and ordering ------------------------------------------------------------------------------

    @Test
    void pendingRequestsAreReceivedAndOrderedByPriorityThenWaitingTime() {
        orders.add(order("ORD-1", "PAT-1", "CT-HEAD", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        orders.add(order("ORD-2", "PAT-2", "CT-HEAD", PriorityLevel.STAT_URGENT, "2026-11-30T09:00:00Z"));
        orders.add(order("ORD-3", "PAT-3", "CT-HEAD", PriorityLevel.ROUTINE, "2026-11-10T09:00:00Z"));
        orders.add(order("ORD-4", "PAT-4", "CT-HEAD", PriorityLevel.PREFERENTIAL, "2026-11-29T09:00:00Z"));

        WaitlistSnapshotDTO snapshot = open(null);

        assertEquals(List.of("ORD-2", "ORD-4", "ORD-3", "ORD-1"),
                snapshot.entries().stream().map(WaitlistEntryDTO::orderId).toList());
        assertEquals(List.of(1, 2, 3, 4),
                snapshot.entries().stream().map(WaitlistEntryDTO::queuePosition).toList());
        assertTrue(snapshot.entries().stream().allMatch(e -> e.status() == WaitlistStatus.WAITING));
        assertTrue(auditedActions().contains("WAITLIST_VIEWED"));
    }

    @Test
    void orderingIsDeterministicWhenPriorityAndWaitingTimeAreEqual() {
        orders.add(order("ORD-B", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        orders.add(order("ORD-A", "PAT-2", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));

        List<String> first = orderIds(open(null));
        List<String> second = orderIds(open(null));

        assertEquals(List.of("ORD-A", "ORD-B"), first);
        assertEquals(first, second);
    }

    @Test
    void eachPendingRequestEntersTheWaitlistOnlyOnce() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));

        open(null);
        WaitlistSnapshotDTO again = open(null);

        assertEquals(1, again.entries().size());
        assertEquals(1, auditedActions().stream().filter("WAITLIST_ENTRY_ADDED"::equals).count());
    }

    @Test
    void modalityFilterOnlyChangesWhatIsShownNotThePositions() {
        orders.add(order("ORD-1", "PAT-1", "CT-HEAD", PriorityLevel.STAT_URGENT, "2026-11-20T09:00:00Z", "CT"));
        orders.add(order("ORD-2", "PAT-2", "MRI-BRAIN", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z", "MRI"));

        WaitlistSnapshotDTO mri = open(" mri ");

        assertEquals(List.of("ORD-2"), orderIds(mri));
        assertEquals(2, mri.entries().get(0).queuePosition());
    }

    @Test
    void ineligiblePatientOrMissingExaminationCannotEnterTheWaitlist() {
        orders.add(order("ORD-1", "PAT-BLOCKED", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        orders.add(order("ORD-2", "PAT-2", " ", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));

        WaitlistSnapshotDTO snapshot = open(null);

        assertTrue(snapshot.entries().isEmpty());
        assertEquals(List.of(WaitlistErrorCode.INVALID_WAITLIST_DATA, WaitlistErrorCode.INVALID_WAITLIST_DATA),
                snapshot.intakeIssues().stream().map(WaitlistIntakeIssueDTO::code).toList());
    }

    // --- A1: duplicate active request ------------------------------------------------------------------------

    @Test
    void a1DuplicateActiveRequestIsNotAddedAndShowsTheExistingEntry() {
        orders.add(order("ORD-1", "PAT-1", "CT-HEAD", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        orders.add(order("ORD-2", "PAT-1", "ct-head", PriorityLevel.STAT_URGENT, "2026-11-25T09:00:00Z"));

        WaitlistSnapshotDTO snapshot = open(null);
        open(null);

        assertEquals(List.of("ORD-1"), orderIds(snapshot));
        WaitlistIntakeIssueDTO issue = snapshot.intakeIssues().get(0);
        assertEquals("ORD-2", issue.orderId());
        assertEquals(WaitlistErrorCode.DUPLICATE_WAITLIST_ENTRY, issue.code());
        assertEquals("WAIT-ORD-1", issue.existingEntryId());
        // The duplicate is audited once, not on every view.
        assertEquals(1, auditedActions().stream().filter("WAITLIST_DUPLICATE_REJECTED"::equals).count());
    }

    // --- A2: missing priority --------------------------------------------------------------------------------

    @Test
    void a2RequestWithoutPriorityIsIncompleteWithoutPositionAndCannotBePromoted() {
        orders.add(order("ORD-1", "PAT-1", "CT", null, "2026-11-01T09:00:00Z"));
        orders.add(order("ORD-2", "PAT-2", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));

        WaitlistSnapshotDTO snapshot = open(null);
        WaitlistEntryDTO incomplete = snapshot.entries().get(1);

        assertEquals("ORD-1", incomplete.orderId());
        assertEquals(WaitlistStatus.INCOMPLETE, incomplete.status());
        assertNull(incomplete.queuePosition());
        assertEquals(1, snapshot.entries().get(0).queuePosition());

        WaitlistException confirm = assertThrows(WaitlistException.class,
                () -> service.confirmEntry(action("WAIT-ORD-1", 1L, null)));
        WaitlistException transfer = assertThrows(WaitlistException.class,
                () -> service.transferToBooking(action("WAIT-ORD-1", 1L, null)));
        assertEquals(WaitlistErrorCode.MISSING_PRIORITY, confirm.getCode());
        assertEquals(WaitlistErrorCode.MISSING_PRIORITY, transfer.getCode());
        verify(scheduleService, never()).findCompatibleSlots(any(), any(), any());
    }

    // --- Step 4: confirm -------------------------------------------------------------------------------------

    @Test
    void confirmChangesStateKeepsPositionAndAudits() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);

        WaitlistEntryDTO confirmed = service.confirmEntry(action("WAIT-ORD-1", 1L, null));

        assertEquals(WaitlistStatus.CONFIRMED, confirmed.status());
        assertEquals(2L, confirmed.version());
        assertEquals(1, confirmed.queuePosition());
        assertTrue(auditedActions().contains("WAITLIST_ENTRY_CONFIRMED"));
    }

    @Test
    void staleVersionIsRejectedAsInvalidRequestState() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);

        WaitlistException ex = assertThrows(WaitlistException.class,
                () -> service.confirmEntry(action("WAIT-ORD-1", 7L, null)));

        assertEquals(WaitlistErrorCode.INVALID_REQUEST_STATE, ex.getCode());
        assertTrue(auditedActions().contains("WAITLIST_OPERATION_REJECTED"));
    }

    @Test
    void unknownEntryIsNotFound() {
        WaitlistException ex = assertThrows(WaitlistException.class,
                () -> service.confirmEntry(action("WAIT-NOPE", 1L, null)));
        WaitlistException blank = assertThrows(WaitlistException.class,
                () -> service.confirmEntry(action(" ", 1L, null)));

        assertEquals(WaitlistErrorCode.WAITLIST_ENTRY_NOT_FOUND, ex.getCode());
        assertEquals(WaitlistErrorCode.INVALID_WAITLIST_DATA, blank.getCode());
    }

    // --- A3: priority correction -----------------------------------------------------------------------------

    @Test
    void a3CorrectionStoresOriginalNewReasonActorAndTimeAndReordersTheQueue() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.STAT_URGENT, "2026-11-20T09:00:00Z"));
        orders.add(order("ORD-2", "PAT-2", "CT", PriorityLevel.ROUTINE, "2026-11-25T09:00:00Z"));
        open(null);

        WaitlistEntryDTO corrected = service.correctPriority(new CorrectPriorityRequestDTO("WAIT-ORD-2",
                PriorityLevel.STAT_URGENT, 1L, " clinical worsening ", STAFF, STAFF_ROLE));

        assertEquals(PriorityLevel.STAT_URGENT, corrected.priority());
        assertEquals(PriorityLevel.ROUTINE, corrected.originalPriority());
        assertEquals(1, corrected.corrections().size());
        var correction = corrected.corrections().get(0);
        assertEquals(PriorityLevel.ROUTINE, correction.previousPriority());
        assertEquals(PriorityLevel.STAT_URGENT, correction.newPriority());
        assertEquals("clinical worsening", correction.reason());
        assertEquals(STAFF, correction.correctedBy());
        assertEquals(NOW, correction.correctedAt());
        // Same priority now, ORD-1 waited longer, so ORD-2 is second.
        assertEquals(2, corrected.queuePosition());

        AuditEventDTO event = auditEvent("WAITLIST_PRIORITY_CORRECTED");
        assertEquals("ROUTINE", event.previousValue());
        assertEquals("STAT_URGENT", event.newValue());
        assertEquals(STAFF, event.actorId());
        assertTrue(event.details().contains("clinical worsening"));
    }

    @Test
    void a3CorrectionOfIncompleteEntryMakesItWaitingWithAPosition() {
        orders.add(order("ORD-1", "PAT-1", "CT", null, "2026-11-20T09:00:00Z"));
        open(null);

        WaitlistEntryDTO corrected = service.correctPriority(new CorrectPriorityRequestDTO("WAIT-ORD-1",
                PriorityLevel.PREFERENTIAL, 1L, "priority confirmed by physician", STAFF, STAFF_ROLE));

        assertEquals(WaitlistStatus.WAITING, corrected.status());
        assertEquals(1, corrected.queuePosition());
        assertNull(corrected.corrections().get(0).previousPriority());
    }

    @Test
    void correctionWithoutReasonOrWithSamePriorityIsRejected() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);

        WaitlistException noReason = assertThrows(WaitlistException.class, () -> service.correctPriority(
                new CorrectPriorityRequestDTO("WAIT-ORD-1", PriorityLevel.STAT_URGENT, 1L, " ", STAFF, STAFF_ROLE)));
        WaitlistException noPriority = assertThrows(WaitlistException.class, () -> service.correctPriority(
                new CorrectPriorityRequestDTO("WAIT-ORD-1", null, 1L, "reason", STAFF, STAFF_ROLE)));
        WaitlistException same = assertThrows(WaitlistException.class, () -> service.correctPriority(
                new CorrectPriorityRequestDTO("WAIT-ORD-1", PriorityLevel.ROUTINE, 1L, "reason", STAFF, STAFF_ROLE)));

        assertEquals(WaitlistErrorCode.INVALID_WAITLIST_DATA, noReason.getCode());
        assertEquals(WaitlistErrorCode.INVALID_WAITLIST_DATA, noPriority.getCode());
        assertEquals(WaitlistErrorCode.INVALID_WAITLIST_DATA, same.getCode());
    }

    // --- Removal ---------------------------------------------------------------------------------------------

    @Test
    void removalNeedsAReasonIsAuditedAndTheOrderDoesNotComeBack() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);

        WaitlistException noReason = assertThrows(WaitlistException.class,
                () -> service.removeEntry(action("WAIT-ORD-1", 1L, "  ")));
        WaitlistEntryDTO removed = service.removeEntry(action("WAIT-ORD-1", 1L, "patient moved to another area"));

        assertEquals(WaitlistErrorCode.INVALID_WAITLIST_DATA, noReason.getCode());
        assertEquals(WaitlistStatus.REMOVED, removed.status());
        assertNull(removed.queuePosition());
        assertTrue(open(null).entries().isEmpty());
        AuditEventDTO event = auditEvent("WAITLIST_ENTRY_REMOVED");
        assertEquals("WAITING", event.previousValue());
        assertEquals("REMOVED", event.newValue());
        assertTrue(event.details().contains("patient moved to another area"));
    }

    // --- Steps 6-7: transfer to booking ----------------------------------------------------------------------

    @Test
    void confirmedRequestIsTransferredToBookingWithItsPriorityContext() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);
        service.correctPriority(new CorrectPriorityRequestDTO("WAIT-ORD-1", PriorityLevel.PREFERENTIAL, 1L,
                "pain increased", STAFF, STAFF_ROLE));
        service.confirmEntry(action("WAIT-ORD-1", 2L, null));
        when(scheduleService.findCompatibleSlots(eq("CT"), any(), any())).thenReturn(List.of(slot()));

        WaitlistEntryDTO transferred = service.transferToBooking(action("WAIT-ORD-1", 3L, null));

        assertEquals(WaitlistStatus.TRANSFERRED_TO_BOOKING, transferred.status());
        assertEquals(PriorityLevel.PREFERENTIAL, transferred.priority());
        assertEquals(1, transferred.corrections().size());
        assertEquals(PriorityLevel.PREFERENTIAL, orders.transferredPriority);
        assertEquals("ORD-1", orders.transferredOrderId);
        // Looks for capacity from now to now + 14 days (default policy).
        LocalDateTime from = LocalDateTime.ofInstant(NOW, ZoneOffset.UTC);
        verify(scheduleService).findCompatibleSlots("CT", from, from.plusDays(14));
        assertTrue(open(null).entries().isEmpty());
    }

    @Test
    void onlyConfirmedEntriesCanBeTransferred() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);

        WaitlistException ex = assertThrows(WaitlistException.class,
                () -> service.transferToBooking(action("WAIT-ORD-1", 1L, null)));

        assertEquals(WaitlistErrorCode.INVALID_REQUEST_STATE, ex.getCode());
        assertNull(orders.transferredOrderId);
    }

    @Test
    void a4WithoutCapacityTheRequestKeepsWaitingAndNothingIsTransferred() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);
        service.confirmEntry(action("WAIT-ORD-1", 1L, null));
        when(scheduleService.findCompatibleSlots(any(), any(), any())).thenReturn(List.of());

        WaitlistException ex = assertThrows(WaitlistException.class,
                () -> service.transferToBooking(action("WAIT-ORD-1", 2L, null)));

        assertEquals(WaitlistErrorCode.CAPACITY_UNAVAILABLE, ex.getCode());
        WaitlistEntryDTO entry = open(null).entries().get(0);
        assertEquals(WaitlistStatus.CONFIRMED, entry.status());
        assertEquals(1, entry.queuePosition());
        assertNull(orders.transferredOrderId);
        assertTrue(auditedActions().contains("WAITLIST_CAPACITY_UNAVAILABLE"));
    }

    // --- A5: unauthorized operation / policy separation ------------------------------------------------------

    @Test
    void a5UnauthorizedPriorityChangeIsDeniedAndTheQueueRemainsUnchanged() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);

        WaitlistException physician = assertThrows(WaitlistException.class, () -> service.correctPriority(
                new CorrectPriorityRequestDTO("WAIT-ORD-1", PriorityLevel.STAT_URGENT, 1L, "urgent",
                        "phy-1", "PHYSICIAN")));

        assertEquals(WaitlistErrorCode.UNAUTHORIZED_OPERATION, physician.getCode());
        WaitlistEntryDTO unchanged = open(null).entries().get(0);
        assertEquals(PriorityLevel.ROUTINE, unchanged.priority());
        assertEquals(1L, unchanged.version());
        assertTrue(auditedActions().contains("WAITLIST_ACCESS_DENIED"));
    }

    @Test
    void systemAdministratorConfiguresPolicyButCannotOperateTheQueue() {
        PendingOrderGateway gateway = mock(PendingOrderGateway.class);
        WaitlistServiceImpl guarded = new WaitlistServiceImpl(repository, gateway, patientId -> true,
                scheduleService, new DefaultWaitlistPolicyGateway(), AccessControlService.standardRolesOnly(), audit, clock);

        WaitlistException admin = assertThrows(WaitlistException.class,
                () -> guarded.getWaitlist(null, "admin-1", "SYSTEM_ADMINISTRATOR"));
        WaitlistException anonymous = assertThrows(WaitlistException.class,
                () -> guarded.removeEntry(action("WAIT-ORD-1", 1L, "reason", " ", STAFF_ROLE)));

        assertEquals(WaitlistErrorCode.UNAUTHORIZED_OPERATION, admin.getCode());
        assertEquals(WaitlistErrorCode.UNAUTHORIZED_OPERATION, anonymous.getCode());
        verify(gateway, never()).listPendingOrders();
    }

    @Test
    void refusalStillReachesCallerWhenTheAuditServiceFails() {
        org.mockito.Mockito.doThrow(new IllegalStateException("audit down")).when(audit).recordEvent(any());

        WaitlistException ex = assertThrows(WaitlistException.class,
                () -> service.getWaitlist(null, "phy-1", "PHYSICIAN"));

        assertEquals(WaitlistErrorCode.UNAUTHORIZED_OPERATION, ex.getCode());
    }

    @Test
    void inMemoryPendingOrderGatewayKeepsTheTransferredPriorityForBooking() {
        InMemoryPendingOrderGateway gateway = new InMemoryPendingOrderGateway();

        gateway.transferToBooking("ORD-1002", PriorityLevel.STAT_URGENT);
        gateway.transferToBooking("UNKNOWN", PriorityLevel.STAT_URGENT);
        gateway.transferToBooking("ORD-1001", null);

        assertEquals(PriorityLevel.STAT_URGENT, gateway.findByOrderId("ORD-1002").orElseThrow().priority());
        assertEquals(PriorityLevel.STAT_URGENT, gateway.findByOrderId("ORD-1001").orElseThrow().priority());
        assertTrue(gateway.findByOrderId("UNKNOWN").isEmpty());
    }

    // --- Review of PR #216: read without side effects, audit before change, hand-off before save --------------

    @Test
    void readingTheWaitlistNeverChangesIt() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));

        WaitlistSnapshotDTO snapshot = service.getWaitlist(null, STAFF, STAFF_ROLE);

        assertTrue(snapshot.entries().isEmpty());
        assertTrue(repository.findActive().isEmpty());
        assertEquals(List.of("WAITLIST_VIEWED"), auditedActions());
    }

    @Test
    void intakeIsExplicitReturnsHowManyWereAddedAndIsIdempotent() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        orders.add(order("ORD-2", "PAT-2", "CT", null, "2026-11-21T09:00:00Z"));

        assertEquals(2, service.receivePendingRequests(STAFF, STAFF_ROLE));
        assertEquals(0, service.receivePendingRequests(STAFF, STAFF_ROLE));
        assertEquals(WaitlistErrorCode.UNAUTHORIZED_OPERATION, assertThrows(WaitlistException.class,
                () -> service.receivePendingRequests("phy-1", "PHYSICIAN")).getCode());
    }

    @Test
    void intakeAuditFailureAddsNothing() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        failAuditOf("WAITLIST_ENTRY_ADDED");

        assertThrows(IllegalStateException.class, () -> service.receivePendingRequests(STAFF, STAFF_ROLE));

        assertTrue(repository.findByOrderId("ORD-1").isEmpty());
    }

    @Test
    void auditFailureOnASuccessfulChangeLeavesTheStoredEntryUnchanged() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);
        failAuditOf("WAITLIST_ENTRY_CONFIRMED", "WAITLIST_PRIORITY_CORRECTED", "WAITLIST_ENTRY_REMOVED");

        assertThrows(IllegalStateException.class, () -> service.confirmEntry(action("WAIT-ORD-1", 1L, null)));
        assertThrows(IllegalStateException.class, () -> service.correctPriority(new CorrectPriorityRequestDTO(
                "WAIT-ORD-1", PriorityLevel.STAT_URGENT, 1L, "worse", STAFF, STAFF_ROLE)));
        assertThrows(IllegalStateException.class, () -> service.removeEntry(action("WAIT-ORD-1", 1L, "moved")));

        var stored = repository.findById("WAIT-ORD-1").orElseThrow();
        assertEquals(WaitlistStatus.WAITING, stored.getStatus());
        assertEquals(PriorityLevel.ROUTINE, stored.getPriority());
        assertEquals(1L, stored.getVersion());
        // A retry with the same version is still accepted once the audit works again.
        org.mockito.Mockito.reset(audit);
        assertEquals(WaitlistStatus.CONFIRMED, service.confirmEntry(action("WAIT-ORD-1", 1L, null)).status());
    }

    @Test
    void saveFailureAfterTheAuditRecordsACompensatingEvent() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);
        repository.failSaves = true;

        assertThrows(IllegalStateException.class, () -> service.confirmEntry(action("WAIT-ORD-1", 1L, null)));

        List<String> actions = auditedActions();
        assertTrue(actions.indexOf("WAITLIST_ENTRY_CONFIRMED") < actions.indexOf("WAITLIST_ENTRY_CONFIRM_FAILED"));
        assertEquals(WaitlistStatus.WAITING, repository.findById("WAIT-ORD-1").orElseThrow().getStatus());
    }

    @Test
    void failedHandOffToBookingKeepsTheEntryConfirmedInTheQueue() {
        orders.add(order("ORD-1", "PAT-1", "CT", PriorityLevel.ROUTINE, "2026-11-20T09:00:00Z"));
        open(null);
        service.confirmEntry(action("WAIT-ORD-1", 1L, null));
        when(scheduleService.findCompatibleSlots(any(), any(), any())).thenReturn(List.of(slot()));
        orders.failHandOff = true;

        assertThrows(IllegalStateException.class, () -> service.transferToBooking(action("WAIT-ORD-1", 2L, null)));

        WaitlistEntryDTO entry = open(null).entries().get(0);
        assertEquals(WaitlistStatus.CONFIRMED, entry.status());
        assertEquals(2L, entry.version());
        assertTrue(auditedActions().contains("WAITLIST_TRANSFER_FAILED"));
        // Once booking is reachable again, the same request can be transferred.
        orders.failHandOff = false;
        assertEquals(WaitlistStatus.TRANSFERRED_TO_BOOKING,
                service.transferToBooking(action("WAIT-ORD-1", 2L, null)).status());
    }

    // --- Helpers ---------------------------------------------------------------------------------------------

    /** What the client does when Admissions Staff open the page: intake (POST) and then the read-only view (GET). */
    private WaitlistSnapshotDTO open(String modality) {
        service.receivePendingRequests(STAFF, STAFF_ROLE);
        return service.getWaitlist(modality, STAFF, STAFF_ROLE);
    }

    /** Makes the audit service fail only for the given actions. */
    private void failAuditOf(String... actions) {
        List<String> failing = List.of(actions);
        org.mockito.Mockito.doAnswer(invocation -> {
            AuditEventDTO event = invocation.getArgument(0);
            if (failing.contains(event.action())) throw new IllegalStateException("audit down");
            return null;
        }).when(audit).recordEvent(any());
    }

    private static PendingExamRequestDTO order(String orderId, String patientId, String examTypeCode,
                                               PriorityLevel priority, String orderedAt) {
        return order(orderId, patientId, examTypeCode, priority, orderedAt, "CT");
    }

    private static PendingExamRequestDTO order(String orderId, String patientId, String examTypeCode,
                                               PriorityLevel priority, String orderedAt, String modality) {
        return new PendingExamRequestDTO(orderId, "N-" + orderId, patientId, examTypeCode, examTypeCode + " exam",
                modality, priority, Instant.parse(orderedAt));
    }

    private static WaitlistActionRequestDTO action(String entryId, long version, String reason) {
        return action(entryId, version, reason, STAFF, STAFF_ROLE);
    }

    private static WaitlistActionRequestDTO action(String entryId, long version, String reason,
                                                   String actorId, String role) {
        return new WaitlistActionRequestDTO(entryId, version, reason, actorId, role);
    }

    private static SlotDTO slot() {
        LocalDateTime start = LocalDateTime.of(2026, 12, 3, 9, 0);
        return new SlotDTO("SLOT-1", "SCH-1", "CT-1", "LOC-1", "CT", start, start.plusMinutes(30),
                1, 0, 1L, true);
    }

    private List<String> orderIds(WaitlistSnapshotDTO snapshot) {
        return snapshot.entries().stream().map(WaitlistEntryDTO::orderId).toList();
    }

    private List<AuditEventDTO> auditEvents() {
        ArgumentCaptor<AuditEventDTO> captor = ArgumentCaptor.forClass(AuditEventDTO.class);
        verify(audit, atLeastOnce()).recordEvent(captor.capture());
        return captor.getAllValues();
    }

    private List<String> auditedActions() {
        return auditEvents().stream().map(AuditEventDTO::action).toList();
    }

    private AuditEventDTO auditEvent(String action) {
        return auditEvents().stream().filter(e -> e.action().equals(action)).findFirst().orElseThrow();
    }

    /** Pending orders of C4 that the test controls; records what the waitlist transfers to booking. */
    private static final class FakePendingOrders implements PendingOrderGateway {
        private final List<PendingExamRequestDTO> pending = new ArrayList<>();
        private String transferredOrderId;
        private PriorityLevel transferredPriority;
        /** When true, the hand-off to booking fails (booking unreachable). */
        private boolean failHandOff;

        void add(PendingExamRequestDTO order) {
            pending.add(order);
        }

        @Override
        public List<PendingExamRequestDTO> listPendingOrders() {
            return List.copyOf(pending);
        }

        @Override
        public Optional<PendingExamRequestDTO> findByOrderId(String orderId) {
            return pending.stream().filter(o -> o.orderId().equals(orderId)).findFirst();
        }

        @Override
        public void markOrderBooked(String orderId) {
            // not used by UC-AAD-03
        }

        @Override
        public void markOrderPending(String orderId) {
            // not used by UC-AAD-03
        }

        @Override
        public void transferToBooking(String orderId, PriorityLevel priority) {
            if (failHandOff) throw new IllegalStateException("booking unreachable");
            transferredOrderId = orderId;
            transferredPriority = priority;
        }
    }

    /** In-memory repository whose save can be made to fail, to test the compensating audit event. */
    private static final class FailingWaitlistRepository extends InMemoryWaitlistRepository {
        private boolean failSaves;

        @Override
        public com.sescam.radiodiagnostics.admissions.domain.WaitlistEntry save(
                com.sescam.radiodiagnostics.admissions.domain.WaitlistEntry entry) {
            if (failSaves) throw new IllegalStateException("storage down");
            return super.save(entry);
        }
    }
}
