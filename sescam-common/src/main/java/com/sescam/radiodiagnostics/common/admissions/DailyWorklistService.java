package com.sescam.radiodiagnostics.common.admissions;

import java.time.LocalDate;
import java.util.List;

/** Public contract for generating, filtering, consulting, and updating the operational daily worklist. */
public interface DailyWorklistService {

    /** Builds a de-duplicated current view for a date, applying the supplied optional filters. */
    List<DailyWorklistEntryDTO> getDailyWorklist(LocalDate date, String resourceId, String modality,
                                                 WorklistStatus status, String actorId, String actorRole);

    /** Validates and records an allowed operational status transition. */
    DailyWorklistEntryDTO updateStatus(UpdateWorklistStatusRequestDTO request);
}
