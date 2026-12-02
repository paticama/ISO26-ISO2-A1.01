package com.sescam.radiodiagnostics.common.orders;

import com.sescam.radiodiagnostics.common.catalogue.ExamTypeDTO;
import com.sescam.radiodiagnostics.common.catalogue.ExamTypeService;
import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SurveillanceContractsTest {

    private static final ExamTypeDTO CHEST = new ExamTypeDTO("XR-CHEST", "Chest X-ray", ModalityType.X_RAY, 10,
            null, false, false, false, null, true);

    private static ExamTypeService catalogue(boolean eligible) {
        return new ExamTypeService() {
            @Override
            public List<ExamTypeDTO> listActiveExamTypes() {
                return List.of(CHEST);
            }

            @Override
            public ExamTypeDTO getActiveExamType(String code) {
                return CHEST;
            }

            @Override
            public boolean isEligibleForSurveillance(String code) {
                return eligible;
            }
        };
    }

    @Test
    @DisplayName("A catalogue that does not know about surveillance offers no eligible types")
    void defaultCatalogueOffersNone() {
        ExamTypeService legacy = new ExamTypeService() {
            @Override
            public List<ExamTypeDTO> listActiveExamTypes() {
                return List.of(CHEST);
            }

            @Override
            public ExamTypeDTO getActiveExamType(String code) {
                return CHEST;
            }
        };
        assertThat(legacy.isEligibleForSurveillance("XR-CHEST")).isFalse();
        assertThat(legacy.listSurveillanceEligibleExamTypes()).isEmpty();
    }

    @Test
    @DisplayName("The eligible list filters the active types by the eligibility flag")
    void eligibleListFilters() {
        assertThat(catalogue(true).listSurveillanceEligibleExamTypes()).containsExactly(CHEST);
        assertThat(catalogue(false).listSurveillanceEligibleExamTypes()).isEmpty();
    }

    @Test
    @DisplayName("Recurrence intervals are 3, 6 and 12 months within a 24-month horizon")
    void intervals() {
        assertThat(RecurrenceInterval.values()).extracting(RecurrenceInterval::months).containsExactly(3, 6, 12);
        assertThat(RecurrenceInterval.values()).extracting(RecurrenceInterval::maxOccurrences).containsExactly(8, 4, 2);
    }

    @Test
    @DisplayName("DTOs copy their lists defensively")
    void defensiveCopies() {
        List<String> acknowledged = new ArrayList<>(List.of("c-1"));
        PeriodicOrderDTO request = new PeriodicOrderDTO("p", "e", "pr", "i", "j", PriorityLevel.ROUTINE,
                RecurrenceInterval.SIX_MONTHS, 1, null, null, null, acknowledged, "dr", "PHYSICIAN");
        acknowledged.clear();
        assertThat(request.acknowledgedConstraintIds()).containsExactly("c-1");
        assertThat(new PeriodicOrderDTO("p", "e", "pr", "i", "j", null, null, 0, null, null, null, null, null, null)
                .acknowledgedConstraintIds()).isEmpty();
        SurveillancePlanDTO plan = new SurveillancePlanDTO("id", "n", "p", "e", "x", null, "pr", "i", "j",
                PriorityLevel.ROUTINE, RecurrenceInterval.SIX_MONTHS, false, null, false, null, null, null, "dr",
                null, null, null, 1);
        assertThat(plan.followUps()).isEmpty();
        assertThatThrownBy(() -> plan.followUps().add(null)).isInstanceOf(UnsupportedOperationException.class);
        assertThat(new IneligibleSurveillanceExamException("m", "XR").getExamTypeCode()).isEqualTo("XR");
    }
}
