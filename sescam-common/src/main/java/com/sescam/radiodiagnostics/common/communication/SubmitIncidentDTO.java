package com.sescam.radiodiagnostics.common.communication;

import java.time.LocalDate;

/**
 * A patient's incident report (UC-PAT-05 steps 3-5). The author is the authenticated patient ({@code actorId}),
 * never a field of the form.
 *
 * @param category                    mandatory
 * @param occurredOn                  day of the incident; mandatory, not in the future
 * @param description                 mandatory, at most {@link #MAX_DESCRIPTION_LENGTH} characters
 * @param linkedItemType              optional; given together with {@code linkedItemId}
 * @param linkedItemId                optional; must be one of the patient's own items (A3)
 * @param emergencyNoticeAcknowledged A2: the patient saw the emergency warning; required for
 *                                    {@link PatientIncidentCategory#CLINICAL_CONCERN}
 * @param actorId                     authenticated patient; it is also the patient id (as in UC-PAT-01)
 * @param actorRole                   role of the authenticated user
 */
public record SubmitIncidentDTO(
        PatientIncidentCategory category,
        LocalDate occurredOn,
        String description,
        LinkedItemType linkedItemType,
        String linkedItemId,
        boolean emergencyNoticeAcknowledged,
        String actorId,
        String actorRole
) {
    /** Longest description accepted by the client and the server. */
    public static final int MAX_DESCRIPTION_LENGTH = 2000;

    /** True when the report refers to an appointment or a procedure (type or id given). */
    public boolean hasLinkedItem() {
        return linkedItemType != null || (linkedItemId != null && !linkedItemId.isBlank());
    }
}
