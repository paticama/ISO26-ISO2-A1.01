package com.sescam.radiodiagnostics.common.orders;

/**
 * Recurrence intervals allowed for a periodic follow-up surveillance plan (UC-PHY-02, FR-PHY-04).
 */
public enum RecurrenceInterval {
    THREE_MONTHS(3),
    SIX_MONTHS(6),
    TWELVE_MONTHS(12);

    /** Longest period a surveillance plan may cover, in months. */
    public static final int MAX_HORIZON_MONTHS = 24;

    private final int months;

    RecurrenceInterval(int months) {
        this.months = months;
    }

    public int months() {
        return months;
    }

    /** Largest number of follow-ups that fit in {@link #MAX_HORIZON_MONTHS} with this interval. */
    public int maxOccurrences() {
        return MAX_HORIZON_MONTHS / months;
    }
}
