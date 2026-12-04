package com.sescam.radiodiagnostics.communication.domain;

import com.sescam.radiodiagnostics.common.communication.NotificationType;

import java.util.Map;
import java.util.Objects;

/**
 * Parameterized notification template per {@link NotificationType}.
 */
public record NotificationTemplate(
        NotificationType type,
        String subjectTemplate,
        String bodyTemplate
) {
    public NotificationTemplate {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(subjectTemplate, "subjectTemplate must not be null");
        Objects.requireNonNull(bodyTemplate, "bodyTemplate must not be null");
    }

    public String renderSubject(Map<String, String> variables) {
        return substitute(subjectTemplate, variables);
    }

    public String renderBody(Map<String, String> variables) {
        return substitute(bodyTemplate, variables);
    }

    private static String substitute(String template, Map<String, String> variables) {
        String rendered = template;
        if (variables != null) {
            for (Map.Entry<String, String> entry : variables.entrySet()) {
                String value = entry.getValue() == null ? "" : entry.getValue();
                rendered = rendered.replace("{" + entry.getKey() + "}", value);
            }
        }
        return rendered.trim();
    }
}
