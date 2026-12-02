package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.SubmitIncidentDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IncidentRulesTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 2);
    private final IncidentRules rules = new IncidentRules();

    private static SubmitIncidentDTO req(PatientIncidentCategory cat, LocalDate on, String desc,
                                         LinkedItemType type, String id, boolean ack) {
        return new SubmitIncidentDTO(cat, on, desc, type, id, ack, "PAT-DEMO-1", "PATIENT");
    }

    private List<String> check(SubmitIncidentDTO r) {
        return rules.invalidFields(r, TODAY);
    }

    @Test
    void validRequest() {
        assertThat(check(req(PatientIncidentCategory.WAITING_TIME, TODAY, "Long wait", null, null, false))).isEmpty();
    }

    @Test
    void validWithLinkedItem() {
        assertThat(check(req(PatientIncidentCategory.SCHEDULING, TODAY, "x",
                LinkedItemType.APPOINTMENT, "BKG-DEMO-1", false))).isEmpty();
    }

    @Test
    void missingCategory() {
        assertThat(check(req(null, TODAY, "x", null, null, false))).containsExactly("category");
    }

    @Test
    void missingDate() {
        assertThat(check(req(PatientIncidentCategory.FACILITIES, null, "x", null, null, false)))
                .containsExactly("occurredOn");
    }

    @Test
    void todayAcceptedTomorrowRejected() {
        assertThat(check(req(PatientIncidentCategory.FACILITIES, TODAY, "x", null, null, false))).isEmpty();
        assertThat(check(req(PatientIncidentCategory.FACILITIES, TODAY.plusDays(1), "x", null, null, false)))
                .containsExactly("occurredOn");
    }

    @Test
    void blankAndNullDescription() {
        assertThat(check(req(PatientIncidentCategory.FACILITIES, TODAY, "   ", null, null, false)))
                .containsExactly("description");
        assertThat(check(req(PatientIncidentCategory.FACILITIES, TODAY, null, null, null, false)))
                .containsExactly("description");
    }

    @Test
    void descriptionLengthBoundary() {
        assertThat(check(req(PatientIncidentCategory.FACILITIES, TODAY, "a".repeat(2000), null, null, false)))
                .isEmpty();
        assertThat(check(req(PatientIncidentCategory.FACILITIES, TODAY, "a".repeat(2001), null, null, false)))
                .containsExactly("description");
    }

    @Test
    void linkedTypeWithoutId() {
        assertThat(check(req(PatientIncidentCategory.FACILITIES, TODAY, "x", LinkedItemType.PROCEDURE, " ", false)))
                .containsExactly("linkedItemId");
    }

    @Test
    void linkedIdWithoutType() {
        assertThat(check(req(PatientIncidentCategory.FACILITIES, TODAY, "x", null, "ORD-1", false)))
                .containsExactly("linkedItemType");
    }

    @Test
    void clinicalConcernNeedsAcknowledgement() {
        assertThat(check(req(PatientIncidentCategory.CLINICAL_CONCERN, TODAY, "x", null, null, false)))
                .containsExactly("emergencyNoticeAcknowledged");
        assertThat(check(req(PatientIncidentCategory.CLINICAL_CONCERN, TODAY, "x", null, null, true))).isEmpty();
    }

    @Test
    void allFieldsInOrder() {
        assertThat(check(req(null, null, "", null, "  x", false)))
                .containsExactly("category", "occurredOn", "description", "linkedItemType");
    }
}
