package com.sescam.radiodiagnostics.common.analytics;

/**
 * Adherence of the physician's periodic follow-up surveillance plans (UC-PHY-02) in the period (UC-PHY-06, step 3).
 *
 * <p>A follow-up is <em>due</em> when its due date is in the period and not after today, and it was not cancelled.
 * It is <em>adhered</em> when admissions booked it no later than {@code toleranceDays} after the due date.
 *
 * <p>When the system cannot yet link a booking to a follow-up, {@code available} is {@code false}: due and upcoming
 * are still counted, but adhered, missed and the percentage are 0 and must not be shown as a result.
 *
 * @param available        {@code false} while follow-up bookings cannot be tracked; the view shows {@code note}
 * @param upcoming         follow-ups of the period that are not due yet (not counted in the percentage)
 * @param adherencePercent adhered / due, 0 when nothing is due or adherence is not available
 * @param note             why adherence is not available; {@code null} when it is
 */
public record FollowUpAdherenceDTO(
        boolean available,
        int due,
        int adhered,
        int missed,
        int upcoming,
        double adherencePercent,
        int toleranceDays,
        String note
) {
    public static final String NOT_TRACKED_NOTE = "Not available yet: follow-up bookings cannot be linked to their "
            + "surveillance plan, so adherence cannot be measured.";
}
