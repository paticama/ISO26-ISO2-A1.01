package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.client.communication.PatientSurveyApiClient.SubmitSurveyPayload;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionnaireDTO;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PatientSurveyFormTest {

    private static SurveyQuestionnaireDTO questionnaire() {
        return new SurveyQuestionnaireDTO(List.of(
                new SurveyQuestionDTO("care", "Care quality", true, 1, 5),
                new SurveyQuestionDTO("waiting", "Waiting time", false, 1, 10)), 30);
    }

    @Test
    void requiredAnswersAndRatingBoundsAreValidated() {
        PatientSurveyForm form = new PatientSurveyForm();
        assertThat(form.validate(questionnaire())).containsKey("care");
        form.setRatings(Map.of("care", "0", "waiting", "11"));
        assertThat(form.validate(questionnaire())).containsKeys("care", "waiting");
        form.setRatings(Map.of("care", "not-a-number"));
        assertThat(form.validate(questionnaire())).containsKey("care");
    }

    @Test
    void optionalQuestionCanBeOmittedAndValidValuesBuildPayload() {
        PatientSurveyForm form = new PatientSurveyForm();
        form.setRatings(Map.of("care", "5"));
        form.setComment("  Excellent service. ");
        assertThat(form.validate(questionnaire())).isEmpty();

        SubmitSurveyPayload payload = form.toPayload("EXE-1", questionnaire());
        assertThat(payload.procedureId()).isEqualTo("EXE-1");
        assertThat(payload.ratings()).containsExactly(Map.entry("care", 5));
        assertThat(payload.comment()).isEqualTo("Excellent service.");
    }

    @Test
    void unknownQuestionIdsAreRejectedRatherThanForwarded() {
        PatientSurveyForm form = new PatientSurveyForm();
        form.setRatings(Map.of("care", "4", "not-configured", "3"));
        assertThat(form.validate(questionnaire())).containsKey("ratings");
    }

    @Test
    void blankOptionalValuesAreNotSubmitted() {
        PatientSurveyForm form = new PatientSurveyForm();
        form.setRatings(Map.of("care", "3", "waiting", " "));
        assertThat(form.validate(questionnaire())).isEmpty();
        assertThat(form.toPayload("EXE-1", questionnaire()).ratings()).containsExactly(Map.entry("care", 3));
    }

    @Test
    void commentsLongerThanTheServerLimitAreRejected() {
        PatientSurveyForm form = new PatientSurveyForm();
        form.setRatings(Map.of("care", "3"));
        form.setComment("x".repeat(PatientSurveyForm.MAX_COMMENT_LENGTH + 1));
        assertThat(form.validate(questionnaire())).containsKey("comment");
    }
}
