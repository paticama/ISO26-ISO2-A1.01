package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeNotFoundException;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeService;
import com.sescam.radiodiagnostics.common.orders.FollowUpQueuedEvent;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.SurveillancePlanDTO;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.repository.SurveillancePlanRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * In-memory server-app bridge between C4's {@link com.sescam.radiodiagnostics.common.orders.SurveillanceEventPublisher}
 * and C5's {@link com.sescam.radiodiagnostics.common.admissions.PendingOrderGateway} / booking lookup
 * (ADR-014, UC-PHY-02, UC-AAD-03, UC-AAD-05, UC-PAT-04).
 *
 * <p>In-memory state, like the rest of the stand-in repositories in this server build. Each {@link FollowUpQueuedEvent}
 * emitted by C4 is registered under an explicit scheduling request id ({@code <planId>-F<sequence>}) linked to its
 * surveillance plan and occurrence sequence, so Admissions can queue and book follow-ups and C4 can resolve the
 * corresponding C5 booking without guessing by id prefix.
 */
public class FollowUpSchedulingQueue {

    /** Scheduling ticket queued in C5 for one occurrence of a C4 surveillance plan. */
    public record QueuedFollowUp(
            String requestId,
            String requestNumber,
            String planId,
            String planNumber,
            int sequence,
            String patientId,
            String examTypeCode,
            String examTypeName,
            String modality,
            PriorityLevel priority,
            boolean requiresContrast,
            LocalDate dueDate,
            Instant orderedAt
    ) {
    }

    private final SurveillancePlanRepository surveillancePlanRepository;
    private final ExamTypeService examTypeService;

    private final Map<String, QueuedFollowUp> byRequestId = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> requestIdsByPlanId = new ConcurrentHashMap<>();

    public FollowUpSchedulingQueue(SurveillancePlanRepository surveillancePlanRepository,
                                   ExamTypeService examTypeService) {
        this.surveillancePlanRepository = Objects.requireNonNull(
                surveillancePlanRepository, "surveillancePlanRepository must not be null");
        this.examTypeService = Objects.requireNonNull(
                examTypeService, "examTypeService must not be null");
    }

    /** Deterministic scheduling request identifier for a plan occurrence. */
    public static String requestIdFor(String planId, int sequence) {
        return planId.trim() + "-F" + sequence;
    }

    /** Registers one queued follow-up event published by C4 (idempotent per planId + sequence). */
    public void enqueue(FollowUpQueuedEvent event) {
        if (event == null || isBlank(event.planId()) || isBlank(event.patientId())
                || isBlank(event.examTypeCode()) || event.sequence() < 1) {
            return;
        }
        String planId = event.planId().trim();
        String planNumber = isBlank(event.planNumber()) ? planId : event.planNumber().trim();
        String patientId = event.patientId().trim();
        String examTypeCode = event.examTypeCode().trim();
        String requestId = requestIdFor(planId, event.sequence());
        String requestNumber = planNumber + "-F" + event.sequence();

        ExamMetadata metadata = resolveExamMetadata(planId, examTypeCode);
        Instant orderedAt = event.occurredAt() != null ? event.occurredAt() : Instant.now();

        QueuedFollowUp entry = new QueuedFollowUp(
                requestId,
                requestNumber,
                planId,
                planNumber,
                event.sequence(),
                patientId,
                examTypeCode,
                metadata.examTypeName(),
                metadata.modality(),
                event.priority(),
                event.requiresContrast(),
                event.dueDate(),
                orderedAt
        );
        byRequestId.put(requestId, entry);
        requestIdsByPlanId.computeIfAbsent(planId, k -> ConcurrentHashMap.newKeySet()).add(requestId);
    }

    public Optional<QueuedFollowUp> findByRequestId(String requestId) {
        if (isBlank(requestId)) {
            return Optional.empty();
        }
        return Optional.ofNullable(byRequestId.get(requestId.trim()));
    }

    /** All queued occurrences for a surveillance plan, ordered by sequence. */
    public List<QueuedFollowUp> findByPlanId(String planId) {
        if (isBlank(planId)) {
            return List.of();
        }
        Set<String> ids = requestIdsByPlanId.get(planId.trim());
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream()
                .map(byRequestId::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparingInt(QueuedFollowUp::sequence))
                .toList();
    }

    /**
     * Returns the earliest unbooked occurrence for each surveillance plan, so multi-occurrence plans are scheduled
     * sequentially without triggering false duplicate-entry rejections in UC-AAD-03's waitlist intake.
     */
    public List<QueuedFollowUp> findNextPendingPerPlan(Predicate<String> isBooked) {
        Predicate<String> booked = isBooked != null ? isBooked : id -> false;
        List<QueuedFollowUp> pending = new ArrayList<>();
        for (String planId : requestIdsByPlanId.keySet()) {
            findByPlanId(planId).stream()
                    .filter(entry -> !booked.test(entry.requestId()))
                    .findFirst()
                    .ifPresent(pending::add);
        }
        pending.sort(Comparator.comparing(QueuedFollowUp::orderedAt, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(QueuedFollowUp::requestId));
        return pending;
    }

    private ExamMetadata resolveExamMetadata(String planId, String examTypeCode) {
        String name = null;
        String modality = null;

        Optional<SurveillancePlan> plan = surveillancePlanRepository.findById(planId);
        if (plan.isPresent()) {
            SurveillancePlanDTO dto = plan.get().toDTO();
            name = dto.examTypeName();
            modality = dto.modality() != null ? dto.modality().name() : null;
        }
        if (name == null || modality == null) {
            try {
                ExamTypeDTO exam = examTypeService.getActiveExamType(examTypeCode);
                if (name == null) {
                    name = exam.name();
                }
                if (modality == null && exam.modality() != null) {
                    modality = exam.modality().name();
                }
            } catch (ExamTypeNotFoundException ignored) {
                // Keep whatever metadata is available; examTypeCode serves as fallback name.
            }
        }
        return new ExamMetadata(name != null ? name : examTypeCode, modality);
    }

    private record ExamMetadata(String examTypeName, String modality) {
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
