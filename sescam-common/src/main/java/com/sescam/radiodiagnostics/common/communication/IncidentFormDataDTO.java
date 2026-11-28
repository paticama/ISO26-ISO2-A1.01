package com.sescam.radiodiagnostics.common.communication;

import java.util.List;

/**
 * What the client needs to show the incident form (UC-PAT-05 step 2).
 *
 * @param categories  categories the patient can choose
 * @param recentItems the patient's recent appointments and procedures, most recent first (may be empty)
 */
public record IncidentFormDataDTO(
        List<PatientIncidentCategory> categories,
        List<LinkableItemDTO> recentItems
) {
    public IncidentFormDataDTO {
        categories = categories == null ? List.of() : List.copyOf(categories);
        recentItems = recentItems == null ? List.of() : List.copyOf(recentItems);
    }
}
