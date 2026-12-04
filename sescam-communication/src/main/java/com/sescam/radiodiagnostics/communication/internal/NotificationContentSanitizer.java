package com.sescam.radiodiagnostics.communication.internal;

import java.util.List;
import java.util.Locale;

/**
 * Ensures external channel notifications never expose diagnostic findings or clinical content (PLAN.md §Product constraints).
 */
public final class NotificationContentSanitizer {

    private static final List<String> FORBIDDEN_CLINICAL_TERMS = List.of(
            "findings:", "conclusion:", "diagnosis:", "carcinoma", "malignancy", "tumor", "fracture", "critical alert"
    );

    private NotificationContentSanitizer() {
    }

    public static String sanitizeForExternalChannel(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String lower = text.toLowerCase(Locale.ROOT);
        for (String term : FORBIDDEN_CLINICAL_TERMS) {
            if (lower.contains(term)) {
                return "You have a new update in your SESCAM patient portal. Sign in to view details.";
            }
        }
        return text;
    }
}
