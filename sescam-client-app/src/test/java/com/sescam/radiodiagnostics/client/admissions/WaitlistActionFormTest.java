package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WaitlistActionFormTest {

    private static WaitlistActionForm form(String priority, String reason) {
        WaitlistActionForm form = new WaitlistActionForm();
        form.setNewPriority(priority);
        form.setReason(reason);
        form.setExpectedVersion(3L);
        form.setModality("CT");
        return form;
    }

    @Test
    void validCorrectionBuildsTrimmedPayload() {
        WaitlistActionForm form = form(" stat_urgent ", "  worse pain ");

        assertTrue(form.validateCorrection().isEmpty());
        assertEquals(new WaitlistApiClient.PriorityCorrectionPayload(PriorityLevel.STAT_URGENT, 3L, "worse pain"),
                form.toCorrectionPayload());
        assertEquals("CT", form.getModality());
    }

    @Test
    void correctionNeedsKnownPriorityAndReason() {
        assertEquals(2, form("", " ").validateCorrection().size());
        assertTrue(form("VERY_URGENT", "reason").validateCorrection().containsKey("newPriority"));
        assertTrue(form("ROUTINE", null).validateCorrection().containsKey("reason"));
        assertNull(form("VERY_URGENT", "r").selectedPriority());
    }

    @Test
    void removalNeedsAReason() {
        assertTrue(form(null, " ").validateRemoval().containsKey("reason"));
        WaitlistActionForm ok = form(null, " duplicated by phone ");
        assertTrue(ok.validateRemoval().isEmpty());
        assertEquals(new WaitlistApiClient.RemovalPayload(3L, "duplicated by phone"), ok.toRemovalPayload());
        assertEquals(3L, ok.getExpectedVersion());
        assertNull(ok.getNewPriority());
        assertEquals(" duplicated by phone ", ok.getReason());
    }
}
