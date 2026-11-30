package com.sescam.radiodiagnostics.common.admissions;

import java.time.LocalDate;
import java.util.List;

/** UC-AAD-04 public worklist contract. */
public interface WorklistService {
    List<WorklistItemDTO> getDailyWorklist(LocalDate date, String resourceId, String modality,
                                          WorklistStatus status, String actorId, String actorRole);

    WorklistItemDTO updateStatus(UpdateWorklistStatusRequestDTO request);
}
