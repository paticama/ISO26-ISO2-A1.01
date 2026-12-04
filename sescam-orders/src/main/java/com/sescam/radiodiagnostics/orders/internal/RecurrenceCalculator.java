package com.sescam.radiodiagnostics.orders.internal;

import com.sescam.radiodiagnostics.common.orders.RecurrenceInterval;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Computes the due dates of the follow-ups of a surveillance plan (step 7 of UC-PHY-02).
 *
 * <p>Each date is counted from the start date ({@code start + n x interval}), not from the previous follow-up, so
 * month-end dates do not drift: 31 Jan + 3 months is 30 Apr, and + 6 months is 31 Jul.
 */
public class RecurrenceCalculator {

    public List<LocalDate> dueDates(LocalDate start, RecurrenceInterval interval, int occurrences) {
        Objects.requireNonNull(start, "start");
        Objects.requireNonNull(interval, "interval");
        if (occurrences < 1 || occurrences > interval.maxOccurrences()) {
            throw new IllegalArgumentException("occurrences must be between 1 and " + interval.maxOccurrences());
        }
        List<LocalDate> dates = new ArrayList<>(occurrences);
        for (int n = 1; n <= occurrences; n++) {
            dates.add(start.plusMonths((long) n * interval.months()));
        }
        return dates;
    }
}
