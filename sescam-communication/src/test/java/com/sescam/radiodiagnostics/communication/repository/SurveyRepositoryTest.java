package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.Survey;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class SurveyRepositoryTest {
    @Test void savesByUniqueProcedureAndFindsResponse() {
        InMemorySurveyRepository repository = new InMemorySurveyRepository();
        Survey survey = new Survey("SUR-1", "PAT-1", "EXE-1", Map.of("q", 4), null, Instant.EPOCH);
        assertSame(survey, repository.save(survey));
        assertSame(survey, repository.findByProcedureId("EXE-1").orElseThrow());
        assertThrows(IllegalStateException.class, () -> repository.save(survey));
        assertEquals(1, repository.findAll().size());
        assertTrue(repository.findByProcedureId("missing").isEmpty());
    }
}
