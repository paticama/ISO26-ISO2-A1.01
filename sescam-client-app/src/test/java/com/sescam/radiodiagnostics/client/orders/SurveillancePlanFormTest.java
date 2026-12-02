package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SurveillancePlanFormTest {

    private static final List<String> ELIGIBLE = List.of("XR-CHEST", "CT-ABD-C");

    private static SurveillancePlanForm valid() {
        SurveillancePlanForm form = new SurveillancePlanForm();
        form.setPatientId(" PAT-1 ");
        form.setExamTypeCode("XR-CHEST");
        form.setSurveillanceProtocol(" Pulmonary nodule surveillance ");
        form.setClinicalIndication("6 mm nodule");
        form.setClinicalJustification("Fleischner");
        form.setPriority(PriorityLevel.ROUTINE);
        form.setRecurrenceInterval(RecurrenceInterval.SIX_MONTHS);
        form.setOccurrences(4);
        return form;
    }

    @Test
    void validFormBuildsTheTrimmedPayload() {
        SurveillancePlanForm form = valid();
        form.setSourceReportId(" ");
        form.setBaselineOrderId(" ORD-1 ");

        assertThat(form.validate(ELIGIBLE)).isEmpty();
        SurveillanceApiClient.PlanPayload payload = form.toPayload();
        assertThat(payload.patientId()).isEqualTo("PAT-1");
        assertThat(payload.surveillanceProtocol()).isEqualTo("Pulmonary nodule surveillance");
        assertThat(payload.recurrenceInterval()).isEqualTo("SIX_MONTHS");
        assertThat(payload.priority()).isEqualTo("ROUTINE");
        assertThat(payload.occurrences()).isEqualTo(4);
        assertThat(payload.sourceReportId()).isNull();
        assertThat(payload.baselineOrderId()).isEqualTo("ORD-1");
        assertThat(payload.acknowledgedConstraintIds()).isEmpty();
    }

    @Test
    void emptyFormListsEveryMandatoryField() {
        assertThat(new SurveillancePlanForm().validate(ELIGIBLE)).containsOnlyKeys("patientId", "examTypeCode",
                "surveillanceProtocol", "clinicalIndication", "clinicalJustification", "priority",
                "recurrenceInterval", "occurrences");
    }

    @Test
    void followUpsBeyondTheHorizonAreRejected() {
        SurveillancePlanForm form = valid();
        form.setOccurrences(5);
        assertThat(form.validate(ELIGIBLE)).containsOnlyKeys("occurrences");
        assertThat(form.validate(ELIGIBLE).get("occurrences")).contains("At most 4");

        form.setRecurrenceInterval(RecurrenceInterval.THREE_MONTHS);
        form.setOccurrences(8);
        assertThat(form.validate(ELIGIBLE)).isEmpty();
        form.setOccurrences(0);
        assertThat(form.validate(ELIGIBLE)).containsOnlyKeys("occurrences");
    }

    @Test
    void ineligibleExaminationIsFlow3a() {
        SurveillancePlanForm form = valid();
        form.setExamTypeCode("MR-KNEE-C");

        assertThat(form.isIneligible(ELIGIBLE)).isTrue();
        assertThat(form.validate(ELIGIBLE)).containsOnlyKeys("examTypeCode");
        assertThat(valid().isIneligible(ELIGIBLE)).isFalse();
        assertThat(form.isIneligible(null)).isFalse();
        assertThat(form.validate(null)).isEmpty();
    }

    @Test
    void tooLongTextsAreRejected() {
        SurveillancePlanForm form = valid();
        form.setSurveillanceProtocol("p".repeat(SurveillancePlanForm.MAX_PROTOCOL_LENGTH + 1));
        form.setClinicalIndication("i".repeat(SurveillancePlanForm.MAX_TEXT_LENGTH + 1));
        form.setOverrideJustification("o".repeat(SurveillancePlanForm.MAX_TEXT_LENGTH + 1));
        form.setAcknowledgedConstraintIds(null);

        assertThat(form.validate(ELIGIBLE)).containsOnlyKeys("surveillanceProtocol", "clinicalIndication",
                "overrideJustification");
        assertThat(form.getAcknowledgedConstraintIds()).isEmpty();
    }
}
