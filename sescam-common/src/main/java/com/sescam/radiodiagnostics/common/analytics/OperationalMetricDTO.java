package com.sescam.radiodiagnostics.common.analytics;

/** Single calculated operational metric with label, value, and unit (UC-AAD-06). */
public record OperationalMetricDTO(
        String key,
        String label,
        double value,
        String unit
) {
}
