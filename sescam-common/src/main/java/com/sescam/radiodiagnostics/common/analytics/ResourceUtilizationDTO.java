package com.sescam.radiodiagnostics.common.analytics;

/**
 * Utilization of one examination room or equipment (C3 resource) in the period (UC-PHY-06, step 3).
 *
 * @param capacitySlots          slot capacity of the resource in the period (blocked slots excluded)
 * @param bookedSlots            slots booked by anyone
 * @param physicianAppointments  appointments of the physician's orders scheduled in the resource
 * @param occupancyPercent       bookedSlots / capacitySlots, 0 when there is no capacity
 * @param physicianSharePercent  physicianAppointments / capacitySlots, 0 when there is no capacity
 */
public record ResourceUtilizationDTO(
        String resourceId,
        String locationId,
        String modality,
        int capacitySlots,
        int bookedSlots,
        int physicianAppointments,
        double occupancyPercent,
        double physicianSharePercent
) {
}
