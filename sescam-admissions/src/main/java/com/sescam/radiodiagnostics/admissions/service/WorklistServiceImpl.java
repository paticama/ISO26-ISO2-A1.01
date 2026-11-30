package com.sescam.radiodiagnostics.admissions.service;

import com.sescam.radiodiagnostics.admissions.domain.Booking;
import com.sescam.radiodiagnostics.admissions.domain.WorklistItem;
import com.sescam.radiodiagnostics.admissions.repository.BookingRepository;
import com.sescam.radiodiagnostics.admissions.repository.WorklistRepository;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.UpdateWorklistStatusRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistException;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistService;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** UC-AAD-04 service using the canonical, repository-backed worklist projection. */
public class WorklistServiceImpl implements WorklistService {
    private final BookingRepository bookingRepository;
    private final WorklistRepository worklistRepository;
    private final AccessControlService accessControl;
    private final AuditService auditService;
    private final Clock clock;

    public WorklistServiceImpl(BookingRepository bookingRepository, WorklistRepository worklistRepository,
                               AccessControlService accessControl, AuditService auditService, Clock clock) {
        this.bookingRepository = Objects.requireNonNull(bookingRepository);
        this.worklistRepository = Objects.requireNonNull(worklistRepository);
        this.accessControl = Objects.requireNonNull(accessControl);
        this.auditService = Objects.requireNonNull(auditService);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public synchronized List<WorklistItemDTO> getDailyWorklist(LocalDate date, String resourceId, String modality,
                                                                WorklistStatus status, String actorId, String actorRole) {
        requireViewAccess(actorId, actorRole, date == null ? null : date.toString());
        LocalDate target = date == null ? LocalDate.now(clock) : date;
        synchronizeAllBookings();

        List<WorklistItemDTO> result = worklistRepository.findByDate(target).stream()
                .filter(item -> isBlank(resourceId) || item.getResourceId().equalsIgnoreCase(resourceId.trim()))
                .filter(item -> isBlank(modality) || item.getModality().equalsIgnoreCase(modality.trim()))
                .filter(item -> status == null || item.getOperationalStatus() == status)
                .sorted(Comparator.comparing(WorklistItem::getScheduledStart)
                        .thenComparing(WorklistItem::getResourceId)
                        .thenComparing(WorklistItem::getBookingId))
                .map(WorklistItem::toDTO)
                .toList();
        audit("WORKLIST_VIEWED", actorId, target.toString(), "items=" + result.size()
                + "; resource=" + nullToAny(resourceId) + "; modality=" + nullToAny(modality));
        return result;
    }

    @Override
    public synchronized WorklistItemDTO updateStatus(UpdateWorklistStatusRequestDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        if (isBlank(request.actorId()) || !accessControl.canUpdateDailyWorklist(request.actorId(), request.actorRole())) {
            auditRefusal("WORKLIST_ACCESS_DENIED", request.actorId(), request.bookingId(), "Role: " + request.actorRole());
            throw new WorklistException("UNAUTHORIZED_SCOPE", "Not authorized to update operational worklist entries.");
        }
        if (isBlank(request.bookingId()) || request.status() == null) {
            auditRefusal("WORKLIST_UPDATE_REJECTED", request.actorId(), request.bookingId(), "Missing bookingId or status");
            throw new WorklistException("INVALID_STATUS_TRANSITION", "bookingId and status are required.");
        }

        Booking booking = bookingRepository.findById(request.bookingId().trim()).orElse(null);
        if (booking == null || booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.PENDING) {
            auditRefusal("WORKLIST_APPOINTMENT_NOT_FOUND", request.actorId(), request.bookingId(), "Appointment not in current worklist");
            throw new WorklistException("APPOINTMENT_NOT_FOUND", "Appointment was not found on the current worklist.");
        }
        WorklistItem item = worklistRepository.findByBookingId(booking.getBookingId()).orElse(null);
        if (item == null) {
            item = WorklistItem.forBooking(booking);
        } else if (item.synchronize(booking, clock.instant())) {
            worklistRepository.save(item);
        }
        if (!item.isActive()) {
            worklistRepository.remove(booking.getBookingId());
            throw new WorklistException("APPOINTMENT_NOT_FOUND", "Appointment was removed from the current worklist.");
        }
        if (request.status() == WorklistStatus.EXCEPTION && isBlank(request.reason())) {
            auditRefusal("WORKLIST_INVALID_TRANSITION", request.actorId(), booking.getBookingId(), "Exception status requires a reason");
            throw new WorklistException("INVALID_STATUS_TRANSITION", "An exception status requires a reason.");
        }
        try {
            item.updateStatus(request.status(), request.expectedVersion(), request.actorId(), request.reason(), clock.instant());
        } catch (IllegalStateException ex) {
            auditRefusal("WORKLIST_STALE_UPDATE", request.actorId(), booking.getBookingId(),
                    "Expected version " + request.expectedVersion());
            throw new WorklistException("STALE_WORKLIST_DATA", "Reload the worklist; the entry changed concurrently.");
        } catch (IllegalArgumentException ex) {
            auditRefusal("WORKLIST_INVALID_TRANSITION", request.actorId(), booking.getBookingId(),
                    item.getOperationalStatus() + " -> " + request.status());
            throw new WorklistException("INVALID_STATUS_TRANSITION", "Status transition is not permitted; reload permitted states.");
        }
        worklistRepository.save(item);
        audit("WORKLIST_STATUS_UPDATED", request.actorId(), booking.getBookingId(),
                item.getOperationalStatus() + (isBlank(request.reason()) ? "" : "; reason=" + request.reason().trim()));
        return item.toDTO();
    }

    private void synchronizeAllBookings() {
        for (Booking booking : bookingRepository.findAll()) {
            if (booking.getStatus() == BookingStatus.CANCELLED || booking.getStatus() == BookingStatus.PENDING) {
                worklistRepository.remove(booking.getBookingId());
                continue;
            }
            WorklistItem item = worklistRepository.findByBookingId(booking.getBookingId()).orElse(null);
            if (item == null) {
                worklistRepository.save(WorklistItem.forBooking(booking));
            } else if (item.synchronize(booking, clock.instant())) {
                worklistRepository.save(item);
            }
        }
    }

    private void requireViewAccess(String actorId, String actorRole, String target) {
        if (isBlank(actorId) || !accessControl.canViewDailyWorklist(actorId, actorRole)) {
            auditRefusal("WORKLIST_ACCESS_DENIED", actorId, target, "Role: " + actorRole);
            throw new WorklistException("UNAUTHORIZED_SCOPE", "Not authorized to view this worklist.");
        }
    }

    private void audit(String action, String actorId, String targetId, String details) {
        auditService.recordEvent(new AuditEventDTO(action, isBlank(actorId) ? "UNKNOWN" : actorId,
                targetId, null, null, details, clock.instant()));
    }

    private void auditRefusal(String action, String actorId, String targetId, String details) {
        try { audit(action, actorId, targetId, details); }
        catch (RuntimeException ignored) { /* preserve original refusal */ }
    }

    private static boolean isBlank(String value) { return value == null || value.isBlank(); }
    private static String nullToAny(String value) { return isBlank(value) ? "*" : value.trim(); }
}
