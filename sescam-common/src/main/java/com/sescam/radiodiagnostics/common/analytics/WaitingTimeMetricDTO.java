package com.sescam.radiodiagnostics.common.analytics;

/**
 * One patient waiting time of UC-PHY-06 (step 3) in hours, over the orders that reached both ends of the interval.
 *
 * @param sampleSize number of orders measured; 0 when none reached the end of the interval (all values are then 0)
 */
public record WaitingTimeMetricDTO(
        String key,
        String label,
        int sampleSize,
        double averageHours,
        double medianHours,
        double maxHours
) {
    public static WaitingTimeMetricDTO empty(String key, String label) {
        return new WaitingTimeMetricDTO(key, label, 0, 0.0, 0.0, 0.0);
    }
}
