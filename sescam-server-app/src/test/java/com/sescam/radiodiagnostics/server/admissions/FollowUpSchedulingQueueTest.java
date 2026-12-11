package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.FollowUpQueuedEvent;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import com.sescam.radiodiagnostics.orders.domain.FollowUpOccurrence;
import com.sescam.radiodiagnostics.orders.domain.SurveillancePlan;
import com.sescam.radiodiagnostics.orders.internal.InMemoryExamTypeService;
import com.sescam.radiodiagnostics.orders.repository.InMemorySurveillancePlanRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FollowUpSchedulingQueueTest {

    private static final Instant NOW = Instant.parse("2026-12-10T09:00:00Z");

    private InMemorySurveillancePlanRepository planRepository;
    private InMemoryExamTypeService examTypeService;
    private FollowUpSchedulingQueue queue;

    @BeforeEach
    void setUp() {
        planRepository = new InMemorySurveillancePlanRepository();
        examTypeService = new InMemoryExamTypeService();
        queue = new FollowUpSchedulingQueue(planRepository, examTypeService);
    }

    @Test
    void enqueuesEventsUsingPlanMetadataAndIsIdempotent() {
        SurveillancePlan.Details details = new SurveillancePlan.Details(
                "PAT-1", "XR-CHEST", "Chest X-ray", ModalityType.X_RAY,
                "Pulmonary nodule surveillance", "Nodule", "Fleischner",
                PriorityLevel.ROUTINE, RecurrenceInterval.SIX_MONTHS, false,
                null, null, null, null);
        planRepository.save(new SurveillancePlan("SVP-1", "SVP-2026-1", details, "dr-1", NOW,
                LocalDate.of(2026, 12, 10), List.of(new FollowUpOccurrence(1, LocalDate.of(2027, 6, 10)))));

        FollowUpQueuedEvent event = new FollowUpQueuedEvent("SVP-1", "SVP-2026-1", 1, "PAT-1",
                "XR-CHEST", PriorityLevel.ROUTINE, false, LocalDate.of(2027, 6, 10), NOW);
        queue.enqueue(event);
        queue.enqueue(event); // idempotent replay

        assertThat(queue.findByPlanId("SVP-1")).hasSize(1);
        FollowUpSchedulingQueue.QueuedFollowUp entry = queue.findByRequestId("SVP-1-F1").orElseThrow();
        assertThat(entry.requestId()).isEqualTo("SVP-1-F1");
        assertThat(entry.requestNumber()).isEqualTo("SVP-2026-1-F1");
        assertThat(entry.examTypeName()).isEqualTo("Chest X-ray");
        assertThat(entry.modality()).isEqualTo("X_RAY");
        assertThat(entry.orderedAt()).isEqualTo(NOW);
    }

    @Test
    void fallsBackToExamTypeCatalogueAndExamCodeWhenPlanNotStored() {
        queue.enqueue(new FollowUpQueuedEvent("SVP-CAT", " ", 1, "PAT-1", "CT-ABD-C",
                PriorityLevel.PREFERENTIAL, true, LocalDate.of(2027, 3, 1), null));
        queue.enqueue(new FollowUpQueuedEvent("SVP-UNK", "SVP-2026-UNK", 1, "PAT-1", "UNKNOWN-EXAM",
                PriorityLevel.ROUTINE, false, LocalDate.of(2027, 3, 1), NOW));

        FollowUpSchedulingQueue.QueuedFollowUp fromCatalogue = queue.findByRequestId("SVP-CAT-F1").orElseThrow();
        assertThat(fromCatalogue.planNumber()).isEqualTo("SVP-CAT");
        assertThat(fromCatalogue.examTypeName()).isEqualTo("Abdominal CT with contrast");
        assertThat(fromCatalogue.modality()).isEqualTo("CT");
        assertThat(fromCatalogue.orderedAt()).isNotNull();

        FollowUpSchedulingQueue.QueuedFollowUp unknown = queue.findByRequestId("SVP-UNK-F1").orElseThrow();
        assertThat(unknown.examTypeName()).isEqualTo("UNKNOWN-EXAM");
        assertThat(unknown.modality()).isNull();
    }

    @Test
    void exposesOnlyEarliestUnbookedOccurrencePerPlanAndAdvancesWhenBooked() {
        queue.enqueue(new FollowUpQueuedEvent("SVP-MULTI", "SVP-2026-M", 2, "PAT-1", "XR-CHEST",
                PriorityLevel.ROUTINE, false, LocalDate.of(2027, 12, 1), NOW));
        queue.enqueue(new FollowUpQueuedEvent("SVP-MULTI", "SVP-2026-M", 1, "PAT-1", "XR-CHEST",
                PriorityLevel.ROUTINE, false, LocalDate.of(2027, 6, 1), NOW));

        assertThat(queue.findNextPendingPerPlan(null))
                .extracting(FollowUpSchedulingQueue.QueuedFollowUp::requestId)
                .containsExactly("SVP-MULTI-F1");

        assertThat(queue.findNextPendingPerPlan(Set.of("SVP-MULTI-F1")::contains))
                .extracting(FollowUpSchedulingQueue.QueuedFollowUp::requestId)
                .containsExactly("SVP-MULTI-F2");

        assertThat(queue.findNextPendingPerPlan(Set.of("SVP-MULTI-F1", "SVP-MULTI-F2")::contains))
                .isEmpty();
    }

    @Test
    void ignoresInvalidEventsAndBlankLookups() {
        queue.enqueue(null);
        queue.enqueue(new FollowUpQueuedEvent(" ", "N", 1, "PAT-1", "XR-CHEST", PriorityLevel.ROUTINE, false, null, NOW));
        queue.enqueue(new FollowUpQueuedEvent("SVP-X", "N", 0, "PAT-1", "XR-CHEST", PriorityLevel.ROUTINE, false, null, NOW));
        queue.enqueue(new FollowUpQueuedEvent("SVP-X", "N", 1, " ", "XR-CHEST", PriorityLevel.ROUTINE, false, null, NOW));
        queue.enqueue(new FollowUpQueuedEvent("SVP-X", "N", 1, "PAT-1", " ", PriorityLevel.ROUTINE, false, null, NOW));

        assertThat(queue.findNextPendingPerPlan(id -> false)).isEmpty();
        assertThat(queue.findByRequestId(null)).isEmpty();
        assertThat(queue.findByRequestId("   ")).isEmpty();
        assertThat(queue.findByPlanId(null)).isEmpty();
        assertThat(queue.findByPlanId("SVP-UNKNOWN")).isEmpty();
    }
}
