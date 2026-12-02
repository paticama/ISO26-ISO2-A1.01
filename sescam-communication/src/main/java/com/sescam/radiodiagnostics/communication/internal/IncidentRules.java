package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.SubmitIncidentDTO;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Validation rules of UC-PAT-05 (steps 3-5, A1, A2).
 */
public class IncidentRules {

    /** Names of the invalid components of the request, in form order; empty when valid. */
    public List<String> invalidFields(SubmitIncidentDTO r, LocalDate today) {
        List<String> invalid = new ArrayList<>();
        if (r.category() == null) {
            invalid.add("category");
        }
        if (r.occurredOn() == null || r.occurredOn().isAfter(today)) {
            invalid.add("occurredOn");
        }
        if (r.description() == null || r.description().isBlank()
                || r.description().trim().length() > SubmitIncidentDTO.MAX_DESCRIPTION_LENGTH) {
            invalid.add("description");
        }
        if (r.hasLinkedItem()) {
            if (r.linkedItemType() == null) {
                invalid.add("linkedItemType");
            }
            if (r.linkedItemId() == null || r.linkedItemId().isBlank()) {
                invalid.add("linkedItemId");
            }
        }
        if (r.category() == PatientIncidentCategory.CLINICAL_CONCERN && !r.emergencyNoticeAcknowledged()) {
            invalid.add("emergencyNoticeAcknowledged");
        }
        return invalid;
    }
}
