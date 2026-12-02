package com.sescam.radiodiagnostics.common.communication;

/**
 * A3: the linked appointment or procedure does not exist or is not the patient's own. HTTP 403, error
 * {@code ACCESS_DENIED}. Both cases give the same answer, so a patient cannot probe other patients' items.
 */
public class LinkedItemNotOwnedException extends UnauthorizedIncidentAccessException {

    public LinkedItemNotOwnedException(String message) {
        super(message);
    }
}
