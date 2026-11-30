package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.DailyWorklistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.DailyWorklistException;
import com.sescam.radiodiagnostics.common.admissions.DailyWorklistService;
import com.sescam.radiodiagnostics.common.admissions.UpdateWorklistStatusRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatusChangeDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** UC-AAD-04 worklist realization; booking state is read from C5 and operational state is versioned independently. */
public class DailyWorklistServiceImpl implements DailyWorklistService {

    private final BookingRepository bookingRepository;
    private final AccessControlService accessControl;
    private final AuditService auditService;
    private final Clock clock;
    private final Map<String, OperationalState> operationalStates = new HashMap<>();

    public DailyWorklistServiceImpl(BookingRepository bookingRepository, AccessControlService accessControl,
                                    AuditService auditService, Clock clock) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository);
        this.accessControl = Objects.requireNonNull(accessControl);
        this.auditService = Objects.requireNonNull(auditService);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public List<DailyWorklistEntryDTO> getDailyWorklist(LocalDate date, String resourceId, String modality,
                                                        WorklistStatus status, String actorId, String actorRole) {
        requireViewAccess(actorId, actorRole, date == null ? null : date.toString());
        LocalDate targetDate = date == null ? LocalDate.now(clock) : date;
        List<DailyWorklistEntryDTO> result = bookingRepository.findAll().stream()
                .filter(this::isWorklistBooking)
                .filter(booking -> booking.getScheduledStart().toLocalDate().equals(targetDate))
                .map(this::toEntry)
                .filter(entry -> isBlank(resourceId) || entry.resourceId().equalsIgnoreCase(resourceId.trim()))
                .filter(entry -> isBlank(modality) || entry.modality().equalsIgnoreCase(modality.trim()))
                .filter(entry -> status == null || entry.operationalStatus() == status)
                .sorted(Comparator.comparing(DailyWorklistEntryDTO::scheduledStart)
                        .thenComparing(DailyWorklistEntryDTO::resourceId)
                        .thenComparing(DailyWorklistEntryDTO::bookingId))
                .toList();
        audit("WORKLIST_VIEWED", actorId, targetDate.toString(),
                "items=" + result.size() + "; resource=" + nullToAny(resourceId) + "; modality=" + nullToAny(modality));
        return result;
    }

    @Override
    public synchronized DailyWorklistEntryDTO updateStatus(UpdateWorklistStatusRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        if (isBlank(request.actorId()) || !accessControl.canUpdateDailyWorklist(request.actorId(), request.actorRole())) {
            auditRefusal("WORKLIST_ACCESS_DENIED", request.actorId(), request.bookingId(), "Role: " + request.actorRole());
            throw new DailyWorklistException("UNAUTHORIZED_SCOPE", "Not authorized to update operational worklist entries.");
        }
        if (isBlank(request.bookingId()) || request.status() == null) {
            auditRefusal("WORKLIST_UPDATE_REJECTED", request.actorId(), request.bookingId(), "Missing bookingId or status");
            throw new DailyWorklistException("INVALID_STATUS_TRANSITION", "bookingId and status are required.");
        }
        Booking booking = bookingRepository.findById(request.bookingId().trim()).orElse(null);
        if (booking == null || booking.getStatus() == BookingStatus.CANCELLED) {
            auditRefusal("WORKLIST_APPOINTMENT_NOT_FOUND", request.actorId(), request.bookingId(), "Appointment not on current worklist");
            throw new DailyWorklistException("APPOINTMENT_NOT_FOUND", "Appointment was not found on the current worklist.");
        }
        OperationalState state = stateFor(booking);
        if (state.version != request.expectedVersion()) {
            auditRefusal("WORKLIST_STALE_UPDATE", request.actorId(), booking.getBookingId(), "Expected version " + request.expectedVersion());
            throw new DailyWorklistException("STALE_WORKLIST_DATA", "Worklist entry changed; reload the current worklist before updating.");
        }
        if (!isAllowed(state.status, request.status()) || (request.status() == WorklistStatus.EXCEPTION && isBlank(request.reason()))) {
            auditRefusal("WORKLIST_INVALID_TRANSITION", request.actorId(), booking.getBookingId(),
                    state.status + " -> " + request.status());
            throw new DailyWorklistException("INVALID_STATUS_TRANSITION", "Status transition is not permitted from "
                    + state.status + "; permitted operational states must follow the worklist lifecycle.");
        }
        WorklistStatus previous = state.status;
        state.status = request.status();
        state.version++;
        state.history.add(new WorklistStatusChangeDTO(previous, state.status, request.actorId(),
                trimToNull(request.reason()), clock.instant()));
        audit("WORKLIST_STATUS_UPDATED", request.actorId(), booking.getBookingId(), previous + " -> " + state.status
                + (isBlank(request.reason()) ? "" : "; reason=" + request.reason().trim()));
        return toEntry(booking);
    }

    private DailyWorklistEntryDTO toEntry(Booking booking) {
        OperationalState state = stateFor(booking);
        return new DailyWorklistEntryDTO(booking.getBookingId(), booking.getOrderId(), booking.getPatientId(),
                booking.getResourceId(), booking.getModality(), booking.getScheduledStart(), booking.getScheduledEnd(),
                booking.getStatus(), state.status, state.version, state.history);
    }

    private synchronized OperationalState stateFor(Booking booking) {
        OperationalState state = operationalStates.get(booking.getBookingId());
        if (state == null) {
            WorklistStatus initial = booking.getStatus() == BookingStatus.EXECUTED
                    ? WorklistStatus.COMPLETED : WorklistStatus.SCHEDULED;
            state = new OperationalState(initial);
            operationalStates.put(booking.getBookingId(), state);
        } else if (booking.getStatus() == BookingStatus.EXECUTED && state.status != WorklistStatus.COMPLETED) {
            WorklistStatus previous = state.status;
            state.status = WorklistStatus.COMPLETED;
            state.version++;
            state.history.add(new WorklistStatusChangeDTO(previous, WorklistStatus.COMPLETED, "SYSTEM",
                    "Execution recorded", clock.instant()));
        }
        return state;
    }

    private boolean isWorklistBooking(Booking booking) {
        return booking.getStatus() != BookingStatus.CANCELLED && booking.getStatus() != BookingStatus.PENDING;
    }

    private static boolean isAllowed(WorklistStatus from, WorklistStatus to) {
        if (to == null || from == to || from == WorklistStatus.COMPLETED) return false;
        return switch (from) {
            case SCHEDULED -> to == WorklistStatus.ARRIVED || to == WorklistStatus.EXCEPTION;
            case ARRIVED -> to == WorklistStatus.IN_PROGRESS || to == WorklistStatus.EXCEPTION;
            case IN_PROGRESS -> to == WorklistStatus.COMPLETED || to == WorklistStatus.EXCEPTION;
            case EXCEPTION -> to == WorklistStatus.ARRIVED || to == WorklistStatus.IN_PROGRESS;
            case COMPLETED -> false;
        };
    }

    private void requireViewAccess(String actorId, String actorRole, String target) {
        if (isBlank(actorId) || !accessControl.canViewDailyWorklist(actorId, actorRole)) {
            auditRefusal("WORKLIST_ACCESS_DENIED", actorId, target, "Role: " + actorRole);
            throw new DailyWorklistException("UNAUTHORIZED_SCOPE", "Not authorized to view this worklist.");
        }
    }

    private void audit(String action, String actorId, String targetId, String details) {
        auditService.recordEvent(new AuditEventDTO(action, isBlank(actorId) ? "UNKNOWN" : actorId,
                targetId, null, null, details, clock.instant()));
    }

    private void auditRefusal(String action, String actorId, String targetId, String details) {
        try {
            audit(action, actorId, targetId, details);
        } catch (RuntimeException ignored) {
            // Preserve the authorization or domain error if refusal auditing is unavailable.
        }
    }

    private static boolean isBlank(String value) { return value == null || value.isBlank(); }
    private static String trimToNull(String value) { return isBlank(value) ? null : value.trim(); }
    private static String nullToAny(String value) { return isBlank(value) ? "*" : value.trim(); }

    private static final class OperationalState {
        private WorklistStatus status;
        private long version;
        private final List<WorklistStatusChangeDTO> history = new ArrayList<>();
        private OperationalState(WorklistStatus status) { this.status = status; }
    }
}
