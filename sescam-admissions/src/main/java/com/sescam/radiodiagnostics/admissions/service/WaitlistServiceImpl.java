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
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Realization of UC-AAD-03: Manage Waitlist and Priority (C5 sescam-admissions v1.2.0).
 * See docs/diagrams/UC-AAD-03 (class design and sequence design diagrams).
 *
 * <p>Rules shared by every operation:
 * <ul>
 *   <li>the role is checked first, so an unauthorized actor never reads or changes the queue (A5);</li>
 *   <li>every change and every refusal is recorded in the audit log (NFR-11);</li>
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

    // --- Steps 1-3: open the waitlist ----------------------------------------------------------------------

    @Override
    public synchronized WaitlistSnapshotDTO getWaitlist(String modality, String actorId, String actorRole) {
        authorize(actorId, actorRole, "waitlist");
        receivePendingRequests(actorId);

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

    /**
     * Step 2: every pending request that is not in the waitlist yet is validated and, if valid, added.
     * Requests are processed oldest first, so for duplicates (A1) the oldest one keeps its place.
     * An order is looked at only once: after that it has an entry or an intake issue.
     */
    private void receivePendingRequests(String actorId) {
        List<PendingExamRequestDTO> requests = pendingOrderGateway.listPendingOrders().stream()
                .filter(request -> !isBlank(request.orderId()))
                .sorted(Comparator.comparing(PendingExamRequestDTO::orderedAt,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PendingExamRequestDTO::orderId))
                .toList();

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
            waitlistRepository.save(entry);
            // A2: an entry without priority is stored, but marked INCOMPLETE.
            String action = entry.getStatus() == WaitlistStatus.INCOMPLETE
                    ? "WAITLIST_ENTRY_INCOMPLETE" : "WAITLIST_ENTRY_ADDED";
            audit(action, actorId, entry.getEntryId(), null, entry.getStatus().name(),
                    "order=" + orderId + "; priority=" + entry.getPriority());
        }
    }

    /** Validates patient (C6) and examination data before the request can enter the waitlist. */
    private boolean isValidRequest(PendingExamRequestDTO request) {
        return !isBlank(request.patientId())
                && !isBlank(request.examTypeCode())
                && request.orderedAt() != null
                && patientEligibilityGateway.isPatientEligible(request.patientId());
    }

    private void rejectRequest(PendingExamRequestDTO request, WaitlistErrorCode code, String existingEntryId,
                               String actorId, String auditAction, String details) {
        waitlistRepository.saveIntakeIssue(new WaitlistIntakeIssueDTO(request.orderId(), request.patientId(),
                code, existingEntryId, clock.instant()));
        audit(auditAction, actorId, request.orderId(), null, code.name(), details);
    }

    // --- Step 4: confirm or correct ------------------------------------------------------------------------

    @Override
    public synchronized WaitlistEntryDTO confirmEntry(WaitlistActionRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request.actorId(), request.actorRole(), request.entryId());
        WaitlistEntry entry = loadEntry(request.entryId(), request.actorId());

        applyOrAuditRefusal(entry, request.actorId(), () -> entry.confirm(request.expectedVersion()));
        waitlistRepository.save(entry);
        audit("WAITLIST_ENTRY_CONFIRMED", request.actorId(), entry.getEntryId(),
                WaitlistStatus.WAITING.name(), entry.getStatus().name(), "priority=" + entry.getPriority());
        return toDTO(entry);
    }

    @Override
    public synchronized WaitlistEntryDTO correctPriority(CorrectPriorityRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request.actorId(), request.actorRole(), request.entryId());
        if (request.newPriority() == null || isBlank(request.reason())) {
            refuse(WaitlistErrorCode.INVALID_WAITLIST_DATA, request.actorId(), request.entryId(),
                    "A priority correction needs the new priority and a reason.");
        }
        WaitlistEntry entry = loadEntry(request.entryId(), request.actorId());

        PriorityLevel previous = entry.getPriority();
        applyOrAuditRefusal(entry, request.actorId(), () -> entry.correctPriority(request.newPriority(),
                request.reason(), request.expectedVersion(), request.actorId(), clock.instant()));
        waitlistRepository.save(entry);
        // A3: original value, new value, reason, actor and timestamp in the audit log as well.
        audit("WAITLIST_PRIORITY_CORRECTED", request.actorId(), entry.getEntryId(),
                String.valueOf(previous), String.valueOf(entry.getPriority()), "reason=" + request.reason().trim());
        return toDTO(entry);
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
        WaitlistEntry entry = loadEntry(request.entryId(), request.actorId());

        WaitlistStatus previous = entry.getStatus();
        applyOrAuditRefusal(entry, request.actorId(), () -> entry.remove(request.expectedVersion()));
        waitlistRepository.save(entry);
        audit("WAITLIST_ENTRY_REMOVED", request.actorId(), entry.getEntryId(),
                previous.name(), entry.getStatus().name(), "reason=" + request.reason().trim());
        return toDTO(entry);
    }

    // --- Steps 6-7: transfer to booking --------------------------------------------------------------------

    @Override
    public synchronized WaitlistEntryDTO transferToBooking(WaitlistActionRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        authorize(request.actorId(), request.actorRole(), request.entryId());
        WaitlistEntry entry = loadEntry(request.entryId(), request.actorId());

        // A2 and state/version checks first, so capacity is only looked up for an eligible entry.
        applyOrAuditRefusal(entry, request.actorId(), () -> entry.requireTransferable(request.expectedVersion()));

        // A4: without a compatible slot the request keeps waiting; nothing changes.
        LocalDateTime from = LocalDateTime.now(clock);
        List<SlotDTO> slots = scheduleService.findCompatibleSlots(entry.getModality(), from,
                from.plusDays(policyGateway.capacityLookaheadDays()));
        if (slots == null || slots.isEmpty()) {
            audit("WAITLIST_CAPACITY_UNAVAILABLE", request.actorId(), entry.getEntryId(), null, null,
                    "No compatible " + entry.getModality() + " slot in the next "
                            + policyGateway.capacityLookaheadDays() + " days");
            throw new WaitlistException(WaitlistErrorCode.CAPACITY_UNAVAILABLE,
                    "No capacity for " + entry.getModality() + " yet. The request keeps waiting in the queue.");
        }

        entry.transferToBooking(request.expectedVersion());
        waitlistRepository.save(entry);
        // Booking interface: UC-AAD-05 receives the request with the waitlist priority (corrected or not).
        pendingOrderGateway.transferToBooking(entry.getOrderId(), entry.getPriority());
        audit("WAITLIST_TRANSFERRED_TO_BOOKING", request.actorId(), entry.getEntryId(),
                WaitlistStatus.CONFIRMED.name(), entry.getStatus().name(),
                "order=" + entry.getOrderId() + "; priority=" + entry.getPriority());
        return toDTO(entry);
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

    /** Runs a domain operation; if the entry refuses it, the refusal is audited and the error goes to the caller. */
    private void applyOrAuditRefusal(WaitlistEntry entry, String actorId, Runnable operation) {
        try {
            operation.run();
        } catch (WaitlistException ex) {
            auditRefusal("WAITLIST_OPERATION_REJECTED", actorId, entry.getEntryId(), ex.getCode().name());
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
        Instant now = clock.instant();
        auditService.recordEvent(new AuditEventDTO(action, isBlank(actorId) ? "UNKNOWN" : actorId,
                targetId, previousValue, newValue, details, now));
    }

    /** Best-effort audit of a refusal, so the original domain error still reaches the caller. */
    private void auditRefusal(String action, String actorId, String targetId, String details) {
        try {
            audit(action, actorId, targetId, null, null, details);
        } catch (RuntimeException ignored) {
            // keep the original refusal
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
