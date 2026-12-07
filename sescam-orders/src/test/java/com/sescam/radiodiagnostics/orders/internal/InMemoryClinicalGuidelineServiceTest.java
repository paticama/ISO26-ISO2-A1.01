package com.sescam.radiodiagnostics.orders.internal;

import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineDTO;
import com.sescam.radiodiagnostics.common.catalogue.ClinicalGuidelineSummaryDTO;
import com.sescam.radiodiagnostics.common.catalogue.GuidelineNotFoundException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryClinicalGuidelineServiceTest {

    private final InMemoryClinicalGuidelineService service = new InMemoryClinicalGuidelineService();

    @Test
    void a4ReturnsOnlyCurrentPublishedVersionAndExcludesDraftWithdrawnAndSuperseded() {
        List<ClinicalGuidelineSummaryDTO> list =
                service.listPublishedGuidelinesForProtocol("pulmonary nodule surveillance");
        assertEquals(1, list.size());
        assertEquals("GL-PN-2", list.get(0).guidelineId());
        assertEquals("2.0", list.get(0).version());
        assertEquals(LocalDate.of(2026, 9, 15), list.get(0).publishedDate());

        ClinicalGuidelineDTO current = service.getPublishedGuideline("GL-PN-2");
        assertEquals("2.0", current.version());
        assertTrue(current.disclaimer().contains("does not replace clinical advice"));

        // Superseded v1.0, withdrawn, and draft are all rejected (A4)
        assertThrows(GuidelineNotFoundException.class, () -> service.getPublishedGuideline("GL-PN-1"));
        assertThrows(GuidelineNotFoundException.class, () -> service.getPublishedGuideline("GL-PN-OLD"));
        assertThrows(GuidelineNotFoundException.class, () -> service.getPublishedGuideline("GL-PN-DRAFT"));
        assertThrows(GuidelineNotFoundException.class, () -> service.getPublishedGuideline(" "));
    }

    @Test
    void a3ReturnsEmptyListForProtocolsWithoutGuidelines() {
        assertTrue(service.listPublishedGuidelinesForProtocol("Unknown protocol").isEmpty());
        assertTrue(service.listPublishedGuidelinesForProtocol(" ").isEmpty());
    }

    @Test
    void noOpBookingLookupReturnsEmpty() {
        assertTrue(new NoOpFollowUpBookingLookupGateway().findBookingForFollowUp("PAT-1", "SVP-1", "SVP-2026-1").isEmpty());
    }
}
