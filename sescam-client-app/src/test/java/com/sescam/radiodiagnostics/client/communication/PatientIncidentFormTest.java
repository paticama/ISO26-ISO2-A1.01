package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.client.communication.PatientIncidentApiClient.SubmitIncidentPayload;
import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.SubmitIncidentDTO;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PatientIncidentFormTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    private static PatientIncidentForm valid() {
        PatientIncidentForm form = new PatientIncidentForm();
        form.setCategory("WAITING_TIME");
        form.setOccurredOn("2026-11-30");
        form.setDescription("  Waited three hours.  ");
        return form;
    }

    @Test
    void validFormHasNoErrors() {
        assertThat(valid().validate(TODAY)).isEmpty();
    }

    @Test
    void a1MissingFieldsAreReportedInOrder() {
        Map<String, String> errors = new PatientIncidentForm().validate(TODAY);
        assertThat(errors.keySet()).containsExactly("category", "occurredOn", "description");
    }

    @Test
    void a1UnknownCategoryIsRejected() {
        PatientIncidentForm form = valid();
        form.setCategory("NOPE");
        assertThat(form.validate(TODAY)).containsKey("category");
    }

    @Test
    void a1FutureDateIsRejectedButTodayIsAccepted() {
        PatientIncidentForm form = valid();
        form.setOccurredOn("2026-12-02");
        assertThat(form.validate(TODAY)).containsKey("occurredOn");
        form.setOccurredOn("2026-12-01");
        assertThat(form.validate(TODAY)).isEmpty();
    }

    @Test
    void a1UnparsableDateIsRejected() {
        PatientIncidentForm form = valid();
        form.setOccurredOn("01/12/2026");
        assertThat(form.validate(TODAY)).containsKey("occurredOn");
    }

    @Test
    void a1BlankDescriptionAndTooLongDescriptionAreRejected() {
        PatientIncidentForm form = valid();
        form.setDescription("   ");
        assertThat(form.validate(TODAY)).containsKey("description");
        form.setDescription("x".repeat(SubmitIncidentDTO.MAX_DESCRIPTION_LENGTH + 1));
        assertThat(form.validate(TODAY)).containsKey("description");
        form.setDescription("x".repeat(SubmitIncidentDTO.MAX_DESCRIPTION_LENGTH));
        assertThat(form.validate(TODAY)).isEmpty();
    }

    @Test
    void lineBreaksSentAsCrlfCountAsOneCharacter() {
        PatientIncidentForm form = valid();
        form.setDescription("x".repeat(1000) + "\r\n" + "x".repeat(SubmitIncidentDTO.MAX_DESCRIPTION_LENGTH - 1001));
        assertThat(form.getDescription()).doesNotContain("\r").hasSize(SubmitIncidentDTO.MAX_DESCRIPTION_LENGTH);
        assertThat(form.validate(TODAY)).isEmpty();
    }

    @Test
    void badLinkedItemsAreRejected() {
        PatientIncidentForm form = valid();
        for (String bad : new String[] {"BOOKING", "FOO:1", "APPOINTMENT:", "APPOINTMENT:  "}) {
            form.setLinkedItem(bad);
            assertThat(form.validate(TODAY)).as(bad).containsKey("linkedItem");
        }
        form.setLinkedItem("PROCEDURE:EXE-1");
        assertThat(form.validate(TODAY)).isEmpty();
    }

    @Test
    void a2ClinicalConcernNeedsAcknowledgement() {
        PatientIncidentForm form = valid();
        form.setCategory("CLINICAL_CONCERN");
        assertThat(form.isClinicalConcern()).isTrue();
        assertThat(form.validate(TODAY)).containsOnlyKeys("emergencyNoticeAcknowledged");
        form.setEmergencyNoticeAcknowledged(true);
        assertThat(form.validate(TODAY)).isEmpty();
    }

    @Test
    void otherCategoriesAreNotClinicalConcerns() {
        assertThat(valid().isClinicalConcern()).isFalse();
        assertThat(new PatientIncidentForm().isClinicalConcern()).isFalse();
    }

    @Test
    void toPayloadWithoutLinkedItemTrimsDescription() {
        SubmitIncidentPayload payload = valid().toPayload();
        assertThat(payload.category()).isEqualTo(PatientIncidentCategory.WAITING_TIME);
        assertThat(payload.occurredOn()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(payload.description()).isEqualTo("Waited three hours.");
        assertThat(payload.linkedItemType()).isNull();
        assertThat(payload.linkedItemId()).isNull();
        assertThat(payload.emergencyNoticeAcknowledged()).isFalse();
    }

    @Test
    void toPayloadSplitsLinkedItem() {
        PatientIncidentForm form = valid();
        form.setLinkedItem("APPOINTMENT:BKG-1");
        form.setEmergencyNoticeAcknowledged(true);
        SubmitIncidentPayload payload = form.toPayload();
        assertThat(payload.linkedItemType()).isEqualTo(LinkedItemType.APPOINTMENT);
        assertThat(payload.linkedItemId()).isEqualTo("BKG-1");
        assertThat(payload.emergencyNoticeAcknowledged()).isTrue();
    }

    @Test
    void gettersReturnWhatWasSet() {
        PatientIncidentForm form = valid();
        form.setLinkedItem("PROCEDURE:EXE-1");
        assertThat(form.getCategory()).isEqualTo("WAITING_TIME");
        assertThat(form.getOccurredOn()).isEqualTo("2026-11-30");
        assertThat(form.getLinkedItem()).isEqualTo("PROCEDURE:EXE-1");
        assertThat(form.getDescription()).startsWith("  Waited");
    }
}
