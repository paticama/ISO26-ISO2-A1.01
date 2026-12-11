package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.common.communication.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class SurveyRulesTest {
    private final SurveyRules rules = new SurveyRules();
    private final List<SurveyQuestionDTO> questions = List.of(new SurveyQuestionDTO("q1", "Question", true, 1, 5));
    @Test void requiredAnswerMustBePresent() {
        assertEquals(List.of("ratings.q1"), rules.invalidFields(new SubmitSurveyDTO("p", Map.of(), null, "a", "PATIENT"), questions));
    }
    @Test void answerWithinInclusiveRangeAccepted() {
        assertTrue(rules.invalidFields(new SubmitSurveyDTO("p", Map.of("q1", 1), null, "a", "PATIENT"), questions).isEmpty());
        assertTrue(rules.invalidFields(new SubmitSurveyDTO("p", Map.of("q1", 5), null, "a", "PATIENT"), questions).isEmpty());
    }
    @Test void unknownAndOutOfRangeAnswersRejected() {
        assertEquals(List.of("ratings.q1"), rules.invalidFields(new SubmitSurveyDTO("p", Map.of("q1", 9), null, "a", "PATIENT"), questions));
        assertEquals(List.of("ratings.other"), rules.invalidFields(new SubmitSurveyDTO("p", Map.of("q1", 3, "other", 2), null, "a", "PATIENT"), questions));
    }
    @Test void commentLengthIsBounded() {
        assertEquals(List.of("comment"), rules.invalidFields(new SubmitSurveyDTO("p", Map.of("q1", 3), "x".repeat(2001), "a", "PATIENT"), questions));
    }
}
