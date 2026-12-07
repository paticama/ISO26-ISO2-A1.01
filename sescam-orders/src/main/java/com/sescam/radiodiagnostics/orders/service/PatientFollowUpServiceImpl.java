package com.sescam.radiodiagnostics.orders.service;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineService;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineNotFoundException;
import com.sescam.radiodiagnostics.common.orders.FollowUpBookingLookupGateway;
import com.sescam.radiodiagnostics.common.orders.FollowUpOccurrenceDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.FollowUpNotFoundException;
import com.sescam.radiodiagnostics.common.orders.LinkedAppointmentDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpDetailDTO;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpService;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.PatientFollowUpSummaryDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedFollowUpAccessException;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Realization of UC-PAT-04: Consult My Follow-ups and Clinical Guidelines (C4 sescam-orders v1.3.0).
 *
 * <p>Read-only patient view over surveillance plans created in UC-PHY-02, enriched with linked bookings from C5 (A2)
 * and current published clinical guidelines from C2 (A3, A4). Every view and refusal is audited (NFR-11).
 */
public class PatientFollowUpServiceImpl implements PatientFollowUpService {

    static final int PENDING_BOOKING_WINDOW_DAYS = 30;

    private final SurveillancePlanRepository planRepository;
    private final ClinicalGuidelineService guidelineService;
    private final FollowUpBookingLookupGateway bookingLookupGateway;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final Clock clock;

    public PatientFollowUpServiceImpl(SurveillancePlanRepository planRepository,
                                      ClinicalGuidelineService guidelineService,
                                      FollowUpBookingLookupGateway bookingLookupGateway,
                                      AccessControlService accessControlService,
                                      AuditService auditService) {
        this(planRepository, guidelineService, bookingLookupGateway, accessControlService,
                auditService, Clock.systemUTC());
    }

    public PatientFollowUpServiceImpl(SurveillancePlanRepository planRepository,
                                      ClinicalGuidelineService guidelineService,
                                      FollowUpBookingLookupGateway bookingLookupGateway,
                                      AccessControlService accessControlService,
                                      AuditService auditService,
                                      Clock clock) {
        this.planRepository = Objects.requireNonNull(planRepository, "planRepository must not be null");
        this.guidelineService = Objects.requireNonNull(guidelineService, "guidelineService must not be null");
        this.bookingLookupGateway = Objects.requireNonNull(bookingLookupGateway, "bookingLookupGateway must not be null");
        this.accessControlService = Objects.requireNonNull(accessControlService, "accessControlService must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public List<PatientFollowUpSummaryDTO> listMyFollowUps(String actorId, String actorRole) {
        ensurePatient(actorId, actorRole, null);
        String patientId = actorId.trim();
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);

        List<PatientFollowUpSummaryDTO> summaries = planRepository.findByPatientId(patientId).stream()
                .map(plan -> toSummary(plan.toDTO(), today))
                .sorted(Comparator.comparing(PatientFollowUpSummaryDTO::nextDueDate,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(PatientFollowUpSummaryDTO::planNumber))
                .toList();

        audit("FOLLOW_UPS_VIEWED", patientId, patientId,
                summaries.size() + " planned follow-up(s) consulted");
        return summaries;
    }

    @Override
    public PatientFollowUpDetailDTO getMyFollowUpDetail(String planId, String actorId, String actorRole) {
        SurveillancePlan plan = loadOwnedPlan(planId, actorId, actorRole);
        SurveillancePlanDTO dto = plan.toDTO();
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);

        Optional<LinkedAppointmentDTO> linkedBooking = bookingLookupGateway.findBookingForFollowUp(
                dto.patientId(), dto.planId(), dto.planNumber());
        LocalDate nextDueDate = resolveNextDueDate(dto.followUps(), today);
        PatientFollowUpStatus status = resolveStatus(dto.followUps(), linkedBooking.orElse(null), today);
        List<ClinicalGuidelineSummaryDTO> guidelines =
                guidelineService.listPublishedGuidelinesForProtocol(dto.surveillanceProtocol());

        audit("FOLLOW_UP_DETAIL_VIEWED", actorId.trim(), dto.planId(),
                "Protocol '" + dto.surveillanceProtocol() + "', " + guidelines.size() + " guideline(s)");

        return new PatientFollowUpDetailDTO(
                dto.planId(), dto.planNumber(), dto.surveillanceProtocol(), dto.examTypeCode(),
                dto.examTypeName(), dto.modality(), dto.recurrenceInterval(), dto.startDate(),
                nextDueDate, status, dto.consent(), dto.followUps(), linkedBooking.orElse(null), guidelines);
    }

    @Override
    public ClinicalGuidelineDTO getGuidelineForFollowUp(String planId, String guidelineId,
                                                        String actorId, String actorRole) {
        SurveillancePlan plan = loadOwnedPlan(planId, actorId, actorRole);
        if (isBlank(guidelineId)) {
            throw new GuidelineNotFoundException(guidelineId, "Clinical guideline identifier is required.");
        }
        String trimmedGuidelineId = guidelineId.trim();
        List<ClinicalGuidelineSummaryDTO> allowed =
                guidelineService.listPublishedGuidelinesForProtocol(plan.getSurveillanceProtocol());
        boolean linkedToProtocol = allowed.stream().anyMatch(g -> g.guidelineId().equals(trimmedGuidelineId));
        if (!linkedToProtocol) {
            auditRefusal("CLINICAL_GUIDELINE_NOT_FOUND", actorId.trim(), trimmedGuidelineId,
                    "Guideline not published for protocol '" + plan.getSurveillanceProtocol() + "'");
            throw new GuidelineNotFoundException(trimmedGuidelineId,
                    "Clinical guideline '" + trimmedGuidelineId + "' is not available for this follow-up protocol.");
        }

        ClinicalGuidelineDTO guideline = guidelineService.getPublishedGuideline(trimmedGuidelineId);
        audit("CLINICAL_GUIDELINE_VIEWED", actorId.trim(), guideline.guidelineId(),
                "Follow-up " + plan.getId() + ", version " + guideline.version());
        return guideline;
    }

    private SurveillancePlan loadOwnedPlan(String planId, String actorId, String actorRole) {
        ensurePatient(actorId, actorRole, planId);
        if (isBlank(planId)) {
            throw new FollowUpNotFoundException(planId, "Follow-up identifier is required.");
        }
        String id = planId.trim();
        SurveillancePlan plan = planRepository.findById(id)
                .orElseThrow(() -> {
                    auditRefusal("FOLLOW_UP_NOT_FOUND", actorId.trim(), id, "Unknown follow-up plan");
                    return new FollowUpNotFoundException(id, "Follow-up plan '" + id + "' was not found.");
                });
        if (!plan.getPatientId().equals(actorId.trim())) {
            auditRefusal("FOLLOW_UP_ACCESS_DENIED", actorId.trim(), plan.getId(),
                    "Follow-up belongs to another patient");
            throw new UnauthorizedFollowUpAccessException("You can only consult your own follow-ups.");
        }
        return plan;
    }

    private void ensurePatient(String actorId, String actorRole, String resourceKey) {
        if (!accessControlService.canConsultFollowUps(actorId, actorRole)) {
            auditRefusal("FOLLOW_UP_ACCESS_DENIED", actorId, resourceKey, "Role: " + actorRole);
            throw new UnauthorizedFollowUpAccessException(
                    "Role '" + actorRole + "' is not allowed to consult patient follow-ups.");
        }
    }

    private PatientFollowUpSummaryDTO toSummary(SurveillancePlanDTO dto, LocalDate today) {
        Optional<LinkedAppointmentDTO> linkedBooking = bookingLookupGateway.findBookingForFollowUp(
                dto.patientId(), dto.planId(), dto.planNumber());
        LocalDate nextDueDate = resolveNextDueDate(dto.followUps(), today);
        PatientFollowUpStatus status = resolveStatus(dto.followUps(), linkedBooking.orElse(null), today);
        String linkedBookingId = linkedBooking
                .filter(b -> b.bookingStatus() != BookingStatus.CANCELLED)
                .map(LinkedAppointmentDTO::bookingId)
                .orElse(null);

        return new PatientFollowUpSummaryDTO(
                dto.planId(), dto.planNumber(), dto.surveillanceProtocol(), dto.examTypeCode(),
                dto.examTypeName(), dto.modality(), dto.recurrenceInterval(), nextDueDate, status, linkedBookingId);
    }

    private static LocalDate resolveNextDueDate(List<FollowUpOccurrenceDTO> occurrences, LocalDate today) {
        if (occurrences == null || occurrences.isEmpty()) {
            return null;
        }
        return occurrences.stream()
                .filter(o -> o.status() != FollowUpStatus.CANCELLED)
                .map(FollowUpOccurrenceDTO::dueDate)
                .filter(d -> !d.isBefore(today))
                .min(LocalDate::compareTo)
                .orElseGet(() -> occurrences.stream()
                        .map(FollowUpOccurrenceDTO::dueDate)
                        .min(LocalDate::compareTo)
                        .orElse(null));
    }

    private static PatientFollowUpStatus resolveStatus(List<FollowUpOccurrenceDTO> occurrences,
                                                       LinkedAppointmentDTO linkedBooking,
                                                       LocalDate today) {
        if (linkedBooking != null) {
            if (linkedBooking.bookingStatus() == BookingStatus.EXECUTED) {
                return PatientFollowUpStatus.COMPLETED;
            }
            if (linkedBooking.bookingStatus() == BookingStatus.BOOKED
                    || linkedBooking.bookingStatus() == BookingStatus.CONFIRMED
                    || linkedBooking.bookingStatus() == BookingStatus.RESCHEDULED) {
                return PatientFollowUpStatus.BOOKED;
            }
        }
        boolean anyScheduled = occurrences.stream().anyMatch(o -> o.status() == FollowUpStatus.SCHEDULED);
        if (anyScheduled) {
            return PatientFollowUpStatus.BOOKED;
        }
        List<FollowUpOccurrenceDTO> queued = occurrences.stream()
                .filter(o -> o.status() == FollowUpStatus.QUEUED)
                .toList();
        if (queued.isEmpty()) {
            return PatientFollowUpStatus.COMPLETED;
        }
        LocalDate threshold = today.plusDays(PENDING_BOOKING_WINDOW_DAYS);
        boolean dueSoon = queued.stream().anyMatch(o -> !o.dueDate().isAfter(threshold));
        return dueSoon ? PatientFollowUpStatus.PENDING_BOOKING : PatientFollowUpStatus.PLANNED;
    }

    private void audit(String action, String actorId, String resourceKey, String details) {
        auditService.recordEvent(new AuditEventDTO(
                action,
                isBlank(actorId) ? "UNKNOWN" : actorId,
                resourceKey,
                null,
                "FOLLOW_UP",
                details,
                clock.instant()
        ));
    }

    private void auditRefusal(String action, String actorId, String resourceKey, String details) {
        try {
            audit(action, actorId, resourceKey, details);
        } catch (RuntimeException ignored) {
            // best effort so refusal errors are not masked
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
