package com.sescam.radiodiagnostics.common.admissions;

/**
 * State of a waitlist entry (UC-AAD-03).
 * <ul>
 *   <li>{@link #WAITING}: received with a priority, waiting for review; it has a queue position.</li>
 *   <li>{@link #INCOMPLETE}: received without priority (A2); no queue position, it cannot be promoted.</li>
 *   <li>{@link #CONFIRMED}: reviewed by Admissions Staff (step 4); it keeps its queue position and can go to
 *       booking.</li>
 *   <li>{@link #TRANSFERRED_TO_BOOKING}: passed to the booking workflow of UC-AAD-05 (step 7). Final.</li>
 *   <li>{@link #REMOVED}: taken out of the waitlist with a reason. Final.</li>
 * </ul>
 */
public enum WaitlistStatus {
    WAITING,
    INCOMPLETE,
    CONFIRMED,
    TRANSFERRED_TO_BOOKING,
    REMOVED
}
