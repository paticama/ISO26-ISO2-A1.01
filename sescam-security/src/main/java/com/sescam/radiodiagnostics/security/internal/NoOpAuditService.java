package com.sescam.radiodiagnostics.security.internal;

import com.sescam.radiodiagnostics.common.security.api.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.api.AuditService;

/** Audit implementation used until UC-ADM-03 provides the real one. It records nothing. */
public class NoOpAuditService implements AuditService {

    @Override
    public void record(AuditEventDTO event) {
        // intentionally empty: replaced by the UC-ADM-03 implementation
    }
}
