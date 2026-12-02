package com.sescam.radiodiagnostics.orders.service;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeService;
import com.sescam.radiodiagnostics.common.orders.ConsentAndPreparationDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpQueuedEvent;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;
import com.sescam.radiodiagnostics.common.orders.IneligibleSurveillanceExamException;
import com.sescam.radiodiagnostics.common.orders.InvalidOrderDataException;
import com.sescam.radiodiagnostics.common.orders.PatientSafetyGateway;
import com.sescam.radiodiagnostics.common.orders.PeriodicOrderDTO;
import com.sescam.radiodiagnostics.common.orders.SafetyAlertException;
import com.sescam.radiodiagnostics.common.orders.SafetyConstraintDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillanceEventPublisher;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanNotFoundException;
import com.sescam.radiodiagnostics.common.orders.SurveillanceService;
import com.sescam.radiodiagnostics.common.orders.UnauthorizedOrderAccessException;
import com.sescam.radiodiagnostics.common.orders.UpcomingFollowUpDTO;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.internal.RecurrenceCalculator;
import com.sescam.radiodiagnostics.orders.internal.SafetyRules;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Realization of UC-PHY-02: Order Periodic Follow-up Surveillance Procedure.
 *
 * <p>Same rules as UC-PHY-01 for the role check, the safety verification (include) and the audit before saving
 * (NFR-11). The plan is stored once; each follow-up is queued for admissions as a {@link FollowUpQueuedEvent}.
 */
public class SurveillanceServiceImpl implements SurveillanceService {

    /** Widest reminder window accepted by {@link #listUpcomingFollowUps}. */
    static final int MAX_DAYS_AHEAD = 365;

    private final SurveillancePlanRepository planRepository;
    private final ExamTypeService examTypeService;
    private final PatientSafetyGateway patientSafetyGateway;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final SurveillanceEventPublisher eventPublisher;
    private final SafetyRules safetyRules;
    private final RecurrenceCalculator recurrenceCalculator;
    private final Clock clock;

    public SurveillanceServiceImpl(SurveillancePlanRepository planRepository,
                                   ExamTypeService examTypeService,
                                   PatientSafetyGateway patientSafetyGateway,
                                   AccessControlService accessControlService,
                                   AuditService auditService,
                                   SurveillanceEventPublisher eventPublisher) {
        this(planRepository, examTypeService, patientSafetyGateway, accessControlService, auditService,
                eventPublisher, new SafetyRules(), new RecurrenceCalculator(), Clock.systemUTC());
    }

    public SurveillanceServiceImpl(SurveillancePlanRepository planRepository,
                                   ExamTypeService examTypeService,
                                   PatientSafetyGateway patientSafetyGateway,
                                   AccessControlService accessControlService,
                                   AuditService auditService,
                                   SurveillanceEventPublisher eventPublisher,
                                   SafetyRules safetyRules,
                                   RecurrenceCalculator recurrenceCalculator,
                                   Clock clock) {
        this.planRepository = Objects.requireNonNull(planRepository, "planRepository must not be null");
        this.examTypeService = Objects.requireNonNull(examTypeService, "examTypeService must not be null");
        this.patientSafetyGateway = Objects.requireNonNull(patientSafetyGateway, "patientSafetyGateway must not be null");
        this.accessControlService = Objects.requireNonNull(accessControlService, "accessControlService must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.eventPublisher = Objects.requireNonNull(eventPublisher, "eventPublisher must not be null");
        this.safetyRules = Objects.requireNonNull(safetyRules, "safetyRules must not be null");
        this.recurrenceCalculator = Objects.requireNonNull(recurrenceCalculator, "recurrenceCalculator must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public List<ExamTypeDTO> listEligibleExamTypes(String actorId, String actorRole) {
        checkRole(actorId, actorRole, null);
        return examTypeService.listSurveillanceEligibleExamTypes();
    }

    @Override
    public SurveillancePlanDTO createSurveillancePlan(PeriodicOrderDTO request) {
        Objects.requireNonNull(request, "request must not be null");
        checkRole(request.actorId(), request.actorRole(), request.patientId());
        validate(request);

        ExamTypeDTO exam = examTypeService.getActiveExamType(request.examTypeCode().trim());

        // 3a: the client already hides recurrence for these types; the server enforces it again.
        if (!examTypeService.isEligibleForSurveillance(exam.code())) {
            auditRefusal("SURVEILLANCE_PLAN_INELIGIBLE_EXAM", request.actorId(), request.patientId(),
                    "Exam " + exam.code() + " is not eligible for periodic surveillance");
            throw new IneligibleSurveillanceExamException("Examination type '" + exam.name()
                    + "' is not eligible for periodic surveillance. Prescribe a single order instead.", exam.code());
        }

        boolean overridden = verifySafety(request, exam);

        boolean attachConsent = exam.requiresContrast() || exam.requiresInformedConsent();
        ConsentAndPreparationDTO consent = attachConsent
                ? new ConsentAndPreparationDTO(exam.requiresInformedConsent(), exam.consentTemplateId(),
                exam.preparationGuide(), exam.requiresFasting(), exam.requiresContrast())
                : null;

        Instant now = clock.instant();
        LocalDate startDate = LocalDate.ofInstant(now, ZoneOffset.UTC);
        List<FollowUpOccurrence> followUps = new ArrayList<>();
        List<LocalDate> dueDates = recurrenceCalculator.dueDates(startDate, request.recurrenceInterval(),
                request.occurrences());
        for (int i = 0; i < dueDates.size(); i++) {
            followUps.add(new FollowUpOccurrence(i + 1, dueDates.get(i)));
        }

        String suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        SurveillancePlan plan = new SurveillancePlan("SVP-" + suffix, "SVP-" + startDate.getYear() + "-" + suffix,
                new SurveillancePlan.Details(request.patientId().trim(), exam.code(), exam.name(), exam.modality(),
                        request.surveillanceProtocol().trim(), request.clinicalIndication().trim(),
                        request.clinicalJustification().trim(), request.priority(), request.recurrenceInterval(),
                        exam.requiresContrast(), consent, overridden ? request.overrideJustification() : null,
                        request.sourceReportId(), request.baselineOrderId()),
                request.actorId(), now, startDate, followUps);

        // Audit before saving (NFR-11): if the audit store fails, nothing is stored or queued.
        audit(overridden ? "SURVEILLANCE_PLAN_OVERRIDE_APPROVED" : "SURVEILLANCE_PLAN_CREATED", request.actorId(),
                plan.getId(), "Plan " + plan.getPlanNumber() + " for patient " + plan.getPatientId() + ", exam "
                        + exam.code() + ", every " + request.recurrenceInterval().months() + " months x "
                        + followUps.size() + (overridden ? ". Override: " + plan.getOverrideJustification() : ""));

        SurveillancePlan saved;
        try {
            saved = planRepository.save(plan);
        } catch (RuntimeException ex) {
            auditRefusal("SURVEILLANCE_PLAN_CREATION_FAILED", request.actorId(), plan.getId(),
                    "Plan " + plan.getPlanNumber() + " was not stored: " + ex.getClass().getSimpleName());
            throw ex;
        }

        for (FollowUpOccurrence followUp : saved.getFollowUps()) {
            eventPublisher.publishFollowUpQueued(new FollowUpQueuedEvent(saved.getId(), saved.getPlanNumber(),
                    followUp.getSequence(), saved.getPatientId(), saved.getExamTypeCode(), saved.getPriority(),
                    saved.isRequiresContrast(), followUp.getDueDate(), now));
        }
        return saved.toDTO();
    }

    @Override
    public SurveillancePlanDTO getSurveillancePlan(String planId, String actorId, String actorRole) {
        checkRole(actorId, actorRole, planId);
        SurveillancePlan plan = planRepository.findById(planId)
                .filter(p -> p.getOrderedBy().equals(actorId))
                .orElseThrow(() -> {
                    auditRefusal("SURVEILLANCE_PLAN_NOT_FOUND", actorId, planId, "Unknown plan or another physician's");
                    return new SurveillancePlanNotFoundException("Surveillance plan '" + planId + "' not found.");
                });
        audit("SURVEILLANCE_PLAN_VIEWED", actorId, plan.getId(), "Patient " + plan.getPatientId());
        return plan.toDTO();
    }

    @Override
    public List<UpcomingFollowUpDTO> listUpcomingFollowUps(int daysAhead, String actorId, String actorRole) {
        checkRole(actorId, actorRole, null);
        if (daysAhead < 0 || daysAhead > MAX_DAYS_AHEAD) {
            throw new InvalidOrderDataException("daysAhead must be between 0 and " + MAX_DAYS_AHEAD + ".",
                    List.of("daysAhead"));
        }
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC);
        LocalDate until = today.plusDays(daysAhead);
        List<UpcomingFollowUpDTO> upcoming = planRepository.findByOrderedBy(actorId).stream()
                .flatMap(plan -> plan.getFollowUps().stream()
                        .filter(f -> f.getStatus() == FollowUpStatus.QUEUED)
                        .filter(f -> !f.getDueDate().isBefore(today) && !f.getDueDate().isAfter(until))
                        .map(f -> new UpcomingFollowUpDTO(plan.getId(), plan.getPlanNumber(), plan.getPatientId(),
                                plan.getExamTypeCode(), plan.getSurveillanceProtocol(), f.getSequence(),
                                f.getDueDate())))
                .sorted(Comparator.comparing(UpcomingFollowUpDTO::dueDate).thenComparing(UpcomingFollowUpDTO::planNumber))
                .toList();
        audit("SURVEILLANCE_FOLLOW_UPS_VIEWED", actorId, "upcoming:" + daysAhead + "d",
                upcoming.size() + " follow-ups due until " + until);
        return upcoming;
    }

    /** include: Verify Patient Safety Constraints and Contrast Allergies, with the A6b override of UC-PHY-01. */
    private boolean verifySafety(PeriodicOrderDTO request, ExamTypeDTO exam) {
        List<SafetyConstraintDTO> incompatible = safetyRules.incompatibleConstraints(
                exam, patientSafetyGateway.getActiveConstraints(request.patientId().trim()));
        if (incompatible.isEmpty()) {
            return false;
        }
        Set<String> acknowledged = new HashSet<>(request.acknowledgedConstraintIds());
        boolean allAcknowledged = incompatible.stream()
                .allMatch(c -> c.constraintId() != null && acknowledged.contains(c.constraintId()));
        if (allAcknowledged && !isBlank(request.overrideJustification())) {
            return true;
        }
        auditRefusal("SURVEILLANCE_PLAN_SAFETY_ALERT", request.actorId(), request.patientId(),
                "Exam " + exam.code() + " incompatible with " + incompatible.stream().map(c -> c.type().name()).toList());
        throw new SafetyAlertException("The patient has safety constraints incompatible with " + exam.name()
                + ". Provide a clinical justification to proceed or cancel the plan.", incompatible);
    }

    private void checkRole(String actorId, String actorRole, String resourceKey) {
        if (isBlank(actorId) || !accessControlService.canOrderProcedures(actorId, actorRole)) {
            auditRefusal("SURVEILLANCE_ACCESS_DENIED", actorId, resourceKey, "Role: " + actorRole);
            throw new UnauthorizedOrderAccessException("Role '" + actorRole
                    + "' may not prescribe or consult surveillance plans.");
        }
    }

    private void validate(PeriodicOrderDTO request) {
        List<String> invalid = new ArrayList<>();
        if (isBlank(request.patientId())) {
            invalid.add("patientId");
        }
        if (isBlank(request.examTypeCode())) {
            invalid.add("examTypeCode");
        }
        if (isBlank(request.surveillanceProtocol())) {
            invalid.add("surveillanceProtocol");
        }
        if (isBlank(request.clinicalIndication())) {
            invalid.add("clinicalIndication");
        }
        if (isBlank(request.clinicalJustification())) {
            invalid.add("clinicalJustification");
        }
        if (request.priority() == null) {
            invalid.add("priority");
        }
        if (request.recurrenceInterval() == null) {
            invalid.add("recurrenceInterval");
        } else if (request.occurrences() < 1 || request.occurrences() > request.recurrenceInterval().maxOccurrences()) {
            invalid.add("occurrences");
        }
        if (!invalid.isEmpty()) {
            auditRefusal("SURVEILLANCE_PLAN_REJECTED", request.actorId(), request.patientId(), "Missing or invalid: " + invalid);
            throw new InvalidOrderDataException("Surveillance plan data is missing or invalid: "
                    + String.join(", ", invalid) + ".", invalid);
        }
    }

    private void audit(String action, String actorId, String resourceKey, String details) {
        auditService.recordEvent(new AuditEventDTO(action, isBlank(actorId) ? "UNKNOWN" : actorId, resourceKey,
                null, null, details, clock.instant()));
    }

    /** Best-effort audit of a refusal: a failing audit store must not hide the clear answer (403, 400, 404, 422). */
    private void auditRefusal(String action, String actorId, String resourceKey, String details) {
        try {
            audit(action, actorId, resourceKey, details);
        } catch (RuntimeException ex) {
            // best effort
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
