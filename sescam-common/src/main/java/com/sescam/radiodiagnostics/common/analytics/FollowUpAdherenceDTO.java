package com.sescam.radiodiagnostics.common.analytics;

/**
 * Adherence of the physician's periodic follow-up surveillance plans (UC-PHY-02) in the period (UC-PHY-06, step 3).
 *
 * <p>A follow-up is <em>due</em> when its due date is in the period and not after today, and it was not cancelled.
 * It is <em>adhered</em> when admissions booked it no later than {@code toleranceDays} after the due date.
 *
 * @param upcoming         follow-ups of the period that are not due yet (not counted in the percentage)
 * @param adherencePercent adhered / due, 0 when nothing is due
 */
public record FollowUpAdherenceDTO(
        int due,
        int adhered,
        int missed,
        int upcoming,
        double adherencePercent,
        int toleranceDays
) {
}
