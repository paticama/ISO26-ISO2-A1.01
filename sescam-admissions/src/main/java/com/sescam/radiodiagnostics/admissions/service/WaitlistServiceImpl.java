package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.domain.WaitlistEntry;
import com.sescam.radiodiagnostics.admissions.repository.WaitlistRepository;
import com.sescam.radiodiagnostics.common.admissions.CorrectPriorityRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.PatientEligibilityGateway;
import com.sescam.radiodiagnostics.common.admissions.PendingExamRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway;
import com.sescam.radiodiagnostics.common.admissions.WaitlistActionRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistErrorCode;
import com.sescam.radiodiagnostics.common.admissions.WaitlistException;
import com.sescam.radiodiagnostics.common.admissions.WaitlistIntakeIssueDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistPolicyGateway;
import com.sescam.radiodiagnostics.common.admissions.WaitlistService;
import com.sescam.radiodiagnostics.common.admissions.WaitlistSnapshotDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.schedules.ScheduleService;
import com.sescam.radiodiagnostics.common.schedules.SlotDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Realization of UC-AAD-03: Manage Waitlist and Priority (C5 sescam-admissions v1.4.0).
 * See docs/diagrams/UC-AAD-03 (class design and sequence design diagrams).
 *
 * <p>Rules shared by every operation:
 * <ul>
 *   <li>the role is checked first, so an unauthorized actor never reads or changes the queue (A5);</li>
 *   <li><b>audit before change</b> (NFR-11): a change is applied to a copy of the entry, the copy is audited and
 *       only then saved. If the audit fails, nothing is saved. If the save fails after the audit, a
 *       compensating {@code ..._FAILED} event is recorded;</li>
 *   <li>reading the waitlist ({@link #getWaitlist}) never changes it; the intake is an explicit step
 *       ({@link #receivePendingRequests});</li>
 *   <li>state rules live in {@link WaitlistEntry}, ordering rules in {@link WaitlistOrdering}.</li>
 * </ul>
 * Methods are synchronized, as in WorklistServiceImpl (UC-AAD-04), because the repository is in memory.
 */
public class WaitlistServiceImpl implements WaitlistService {

    private static final String ENTRY_ID_PREFIX = "WAIT-";

    private final WaitlistRepository waitlistRepository;
    private final PendingOrderGateway pendingOrderGateway;
    private final PatientEligibilityGateway patientEligibilityGateway;
    private final ScheduleService scheduleService;
    private final WaitlistPolicyGateway policyGateway;
    private final WaitlistOrdering ordering;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final Clock clock;

    public WaitlistServiceImpl(WaitlistRepository waitlistRepository,
                               PendingOrderGateway pendingOrderGateway,
                               PatientEligibilityGateway patientEligibilityGateway,
                               ScheduleService scheduleService,
                               WaitlistPolicyGateway policyGateway,
                               AccessControlService accessControlService,
                               AuditService auditService,
                               Clock clock) {
        this.waitlistRepository = Objects.requireNonNull(waitlistRepository);
        this.pendingOrderGateway = Objects.requireNonNull(pendingOrderGateway);
        this.patientEligibilityGateway = Objects.requireNonNull(patientEligibilityGateway);
        this.scheduleService = Objects.requireNonNull(scheduleService);
        this.policyGateway = Objects.requireNonNull(policyGateway);
        this.ordering = new WaitlistOrdering(policyGateway);
        this.accessControlService = Objects.requireNonNull(accessControlService);
        this.auditService = Objects.requireNonNull(auditService);
        this.clock = Objects.requireNonNull(clock);
    }

    // --- Step 2: intake of pending requests ----------------------------------------------------------------

    /**
     * Every pending request that is not in the waitlist yet is validated and, if valid, added. Requests are
     * processed oldest first, so for duplicates (A1) the oldest one keeps its place. An order is looked at only
     * once: after that it has an entry or an intake issue. Each addition is audited before it is stored.
     */
    @Override
    public synchronized int receivePendingRequests(String actorId, String actorRole) {
        authorize(actorId, actorRole, "waitlist-intake");
        List<PendingExamRequestDTO> requests = pendingOrderGateway.listPendingOrders().stream()
                .filter(request -> !isBlank(request.orderId()))
                .sorted(Comparator.comparing(PendingExamRequestDTO::orderedAt,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PendingExamRequestDTO::orderId))
                .toList();

        int added = 0;
        for (PendingExamRequestDTO request : requests) {
            String orderId = request.orderId();
            if (waitlistRepository.findByOrderId(orderId).isPresent() || waitlistRepository.hasIntakeIssue(orderId)) {
                continue; // already processed
            }
            if (!isValidRequest(request)) {
                rejectRequest(request, WaitlistErrorCode.INVALID_WAITLIST_DATA, null, actorId,
                        "WAITLIST_REQUEST_REJECTED", "Patient not eligible or examination data missing");
                continue;
            }
            WaitlistEntry existing = waitlistRepository
                    .findActiveByPatientAndExam(request.patientId(), request.examTypeCode()).orElse(null);
            if (existing != null) {
                // A1: no duplicate entry; the existing one is shown to Admissions Staff.
                rejectRequest(request, WaitlistErrorCode.DUPLICATE_WAITLIST_ENTRY, existing.getEntryId(), actorId,
                        "WAITLIST_DUPLICATE_REJECTED", "Active entry " + existing.getEntryId() + " already exists");
                continue;
            }
            WaitlistEntry entry = WaitlistEntry.fromPendingRequest(ENTRY_ID_PREFIX + orderId, request);
            // A2: an entry without priority is stored, but marked INCOMPLETE.
            String action = entry.getStatus() == WaitlistStatus.INCOMPLETE
                    ? "WAITLIST_ENTRY_INCOMPLETE" : "WAITLIST_ENTRY_ADDED";
            audit(action, actorId, entry.getEntryId(), null, entry.getStatus().name(),
                    "order=" + orderId + "; priority=" + entry.getPriority());
            saveOrAuditFailure(entry, "WAITLIST_ENTRY_ADD_FAILED", actorId);
            added++;
        }
        return added;
    }

    /** Validates patient (C6) and examination data before the request can enter the waitlist. */
    private boolean isValidRequest(PendingExamRequestDTO request) {
        return !isBlank(request.patientId())
                && !isBlank(request.examTypeCode())
                && request.orderedAt() != null
                && patientEligibilityGateway.isPatientEligible(request.patientId());
    }

    /** Audits the rejected request first, then stores it as an intake issue so it is not processed again. */
    private void rejectRequest(PendingExamRequestDTO request, WaitlistErrorCode code, String existingEntryId,
                               String actorId, String auditAction, String details) {
        audit(auditAction, actorId, request.orderId(), null, code.name(), details);
        waitlistRepository.saveIntakeIssue(new WaitlistIntakeIssueDTO(request.orderId(), request.patientId(),
                code, existingEntryId, clock.instant()));
    }

    // --- Steps 1 and 3: read-only view ---------------------------------------------------------------------

    @Override
    public synchronized WaitlistSnapshotDTO getWaitlist(String modality, String actorId, String actorRole) {
        authorize(actorId, actorRole, "waitlist");

        List<WaitlistEntry> active = waitlistRepository.findActive();
        Map<String, Integer> positions = ordering.positions(active);
        List<WaitlistEntryDTO> entries = ordering.order(active).stream()
                .filter(entry -> isBlank(modality) || modality.trim().equalsIgnoreCase(entry.getModality()))
                .map(entry -> entry.toDTO(positions.get(entry.getEntryId())))
                .toList();

        audit("WAITLIST_VIEWED", actorId, "waitlist", null, null,
                "entries=" + entries.size() + "; modality=" + (isBlank(modality) ? "*" : modality.trim()));
        return new WaitlistSnapshotDTO(entries, waitlistRepository.findIntakeIssues());
    }

    // --- Step 4: confirm or correct ------------------------------------------------------------------------

    @Override
    public synchronized WaitlistEntryDTO confirmEntry(WaitlistActionRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request.actorId(), request.actorRole(), request.entryId());
        WaitlistEntry changed = changedCopy(request.entryId(), request.actorId(),
                copy -> copy.confirm(request.expectedVersion()));

        audit("WAITLIST_ENTRY_CONFIRMED", request.actorId(), changed.getEntryId(),
                WaitlistStatus.WAITING.name(), changed.getStatus().name(), "priority=" + changed.getPriority());
        saveOrAuditFailure(changed, "WAITLIST_ENTRY_CONFIRM_FAILED", request.actorId());
        return toDTO(changed);
    }

    @Override
    public synchronized WaitlistEntryDTO correctPriority(CorrectPriorityRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request.actorId(), request.actorRole(), request.entryId());
        if (request.newPriority() == null || isBlank(request.reason())) {
            refuse(WaitlistErrorCode.INVALID_WAITLIST_DATA, request.actorId(), request.entryId(),
                    "A priority correction needs the new priority and a reason.");
        }
        PriorityLevel previous = loadEntry(request.entryId(), request.actorId()).getPriority();
        WaitlistEntry changed = changedCopy(request.entryId(), request.actorId(),
                copy -> copy.correctPriority(request.newPriority(), request.reason(), request.expectedVersion(),
                        request.actorId(), clock.instant()));

        // A3: original value, new value, reason, actor and timestamp in the audit log as well.
        audit("WAITLIST_PRIORITY_CORRECTED", request.actorId(), changed.getEntryId(),
                String.valueOf(previous), String.valueOf(changed.getPriority()), "reason=" + request.reason().trim());
        saveOrAuditFailure(changed, "WAITLIST_PRIORITY_CORRECTION_FAILED", request.actorId());
        return toDTO(changed);
    }

    // --- Removal (postcondition 2) -------------------------------------------------------------------------

    @Override
    public synchronized WaitlistEntryDTO removeEntry(WaitlistActionRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request.actorId(), request.actorRole(), request.entryId());
        if (isBlank(request.reason())) {
            refuse(WaitlistErrorCode.INVALID_WAITLIST_DATA, request.actorId(), request.entryId(),
                    "A removal needs a reason.");
        }
        WaitlistStatus previous = loadEntry(request.entryId(), request.actorId()).getStatus();
        WaitlistEntry changed = changedCopy(request.entryId(), request.actorId(),
                copy -> copy.remove(request.expectedVersion()));

        audit("WAITLIST_ENTRY_REMOVED", request.actorId(), changed.getEntryId(),
                previous.name(), changed.getStatus().name(), "reason=" + request.reason().trim());
        saveOrAuditFailure(changed, "WAITLIST_ENTRY_REMOVAL_FAILED", request.actorId());
        return toDTO(changed);
    }

    // --- Steps 6-7: transfer to booking --------------------------------------------------------------------

    /**
     * Order of the steps, so a request is never lost between the waitlist and booking:
     * checks (A2, state, version) -> capacity (A4) -> audit -> hand-off to booking -> save as transferred.
     * If the hand-off fails, the entry stays CONFIRMED in the queue and a compensating event is recorded.
     */
    @Override
    public synchronized WaitlistEntryDTO transferToBooking(WaitlistActionRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request.actorId(), request.actorRole(), request.entryId());
        WaitlistEntry changed = changedCopy(request.entryId(), request.actorId(),
                copy -> copy.transferToBooking(request.expectedVersion()));

        // A4: without a compatible slot the request keeps waiting; nothing is saved.
        LocalDateTime from = LocalDateTime.now(clock);
        List<SlotDTO> slots = scheduleService.findCompatibleSlots(changed.getModality(), from,
                from.plusDays(policyGateway.capacityLookaheadDays()));
        if (slots == null || slots.isEmpty()) {
            audit("WAITLIST_CAPACITY_UNAVAILABLE", request.actorId(), changed.getEntryId(), null, null,
                    "No compatible " + changed.getModality() + " slot in the next "
                            + policyGateway.capacityLookaheadDays() + " days");
            throw new WaitlistException(WaitlistErrorCode.CAPACITY_UNAVAILABLE,
                    "No capacity for " + changed.getModality() + " yet. The request keeps waiting in the queue.");
        }

        audit("WAITLIST_TRANSFERRED_TO_BOOKING", request.actorId(), changed.getEntryId(),
                WaitlistStatus.CONFIRMED.name(), changed.getStatus().name(),
                "order=" + changed.getOrderId() + "; priority=" + changed.getPriority());
        try {
            // Booking interface first: UC-AAD-05 receives the request with the waitlist priority (A3 included).
            pendingOrderGateway.transferToBooking(changed.getOrderId(), changed.getPriority());
        } catch (RuntimeException ex) {
            // The stored entry was not touched, so it is still CONFIRMED in the queue.
            auditRefusal("WAITLIST_TRANSFER_FAILED", request.actorId(), changed.getEntryId(),
                    "Hand-off to booking failed: " + ex.getClass().getSimpleName() + "; entry stays CONFIRMED");
            throw ex;
        }
        saveOrAuditFailure(changed, "WAITLIST_TRANSFER_FAILED", request.actorId());
        return toDTO(changed);
    }

    // --- Helpers -------------------------------------------------------------------------------------------

    /** A5: first step of every operation. A refused actor never reads or changes the queue. */
    private void authorize(String actorId, String actorRole, String target) {
        if (isBlank(actorId) || !accessControlService.canManageWaitlist(actorId, actorRole)) {
            auditRefusal("WAITLIST_ACCESS_DENIED", actorId, target, "Role: " + actorRole);
            throw new WaitlistException(WaitlistErrorCode.UNAUTHORIZED_OPERATION,
                    "Role '" + actorRole + "' is not authorized to manage the waitlist.");
        }
    }

    private WaitlistEntry loadEntry(String entryId, String actorId) {
        if (isBlank(entryId)) {
            refuse(WaitlistErrorCode.INVALID_WAITLIST_DATA, actorId, null, "entryId is mandatory.");
        }
        String trimmed = entryId.trim();
        return waitlistRepository.findById(trimmed).orElseThrow(() -> {
            auditRefusal("WAITLIST_OPERATION_REJECTED", actorId, trimmed, WaitlistErrorCode.WAITLIST_ENTRY_NOT_FOUND.name());
            return new WaitlistException(WaitlistErrorCode.WAITLIST_ENTRY_NOT_FOUND,
                    "Waitlist entry '" + trimmed + "' was not found.");
        });
    }

    /**
     * Loads the entry and applies the change to a copy; the stored entry stays as it was until the copy is saved.
     * If the entry refuses the change, the refusal is audited and the error goes to the caller.
     */
    private WaitlistEntry changedCopy(String entryId, String actorId, Consumer<WaitlistEntry> change) {
        WaitlistEntry copy = loadEntry(entryId, actorId).copy();
        try {
            change.accept(copy);
        } catch (WaitlistException ex) {
            auditRefusal("WAITLIST_OPERATION_REJECTED", actorId, copy.getEntryId(), ex.getCode().name());
            throw ex;
        }
        return copy;
    }

    /** Saves an audited change; if the save fails, a compensating event says the audited change was not stored. */
    private void saveOrAuditFailure(WaitlistEntry entry, String failedAction, String actorId) {
        try {
            waitlistRepository.save(entry);
        } catch (RuntimeException ex) {
            auditRefusal(failedAction, actorId, entry.getEntryId(), "Not stored: " + ex.getClass().getSimpleName());
            throw ex;
        }
    }

    private void refuse(WaitlistErrorCode code, String actorId, String target, String message) {
        auditRefusal("WAITLIST_OPERATION_REJECTED", actorId, target, code.name());
        throw new WaitlistException(code, message);
    }

    /** DTO with the queue position recalculated over the current active entries. */
    private WaitlistEntryDTO toDTO(WaitlistEntry entry) {
        Map<String, Integer> positions = ordering.positions(waitlistRepository.findActive());
        return entry.toDTO(positions.get(entry.getEntryId()));
    }

    private void audit(String action, String actorId, String targetId, String previousValue, String newValue,
                       String details) {
        auditService.recordEvent(new AuditEventDTO(action, isBlank(actorId) ? "UNKNOWN" : actorId,
                targetId, previousValue, newValue, details, clock.instant()));
    }

    /** Best-effort audit of a refusal or failure, so the original error still reaches the caller. */
    private void auditRefusal(String action, String actorId, String targetId, String details) {
        try {
            audit(action, actorId, targetId, null, null, details);
        } catch (RuntimeException ignored) {
            // keep the original error
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
