package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.communication.domain.NotificationPolicy;

import java.util.Optional;

/** Default notification policy and preparation lookup when C2 is not wired. */
public class DefaultNotificationPolicyGateway implements NotificationPolicyGateway {

    @Override
    public NotificationPolicy getPolicy() {
        return NotificationPolicy.defaults();
    }

    @Override
    public Optional<String> findPreparationInstructions(String examTypeCode) {
        if (examTypeCode == null || examTypeCode.isBlank()) {
            return Optional.empty();
        }
        return Optional.of("Follow standard pre-procedure preparation for " + examTypeCode.trim() + ".");
    }
}
