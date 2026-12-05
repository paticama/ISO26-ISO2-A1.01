package com.sescam.radiodiagnostics.common.analytics;

import java.time.LocalDate;
import java.util.List;

/** Read-only outbound port to C3 (schedules) and C5 (bookings, waitlist, worklist) for UC-AAD-06. */
public interface OperationalDataGateway {

    List<ScheduleCapacitySnapshotDTO> readScheduleCapacity(LocalDate from, LocalDate to,
                                                           String modality, String resourceId, String locationId);

    List<BookingOutcomeSnapshotDTO> readBookingOutcomes(LocalDate from, LocalDate to,
                                                        String modality, String resourceId, String locationId);

    List<WaitlistSnapshotEntryDTO> readWaitlistEntries(String modality);

    List<WorklistSnapshotEntryDTO> readWorklistEntries(LocalDate from, LocalDate to,
                                                       String modality, String resourceId);
}
