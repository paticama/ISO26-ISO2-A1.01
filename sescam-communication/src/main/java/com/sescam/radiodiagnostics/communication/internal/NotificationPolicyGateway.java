package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.communication.domain.NotificationPolicy;

import java.util.Optional;

/** Outbound port to C2 (sescam-catalogue) for notification policies and exam preparation guides. */
public interface NotificationPolicyGateway {

    NotificationPolicy getPolicy();

    Optional<String> findPreparationInstructions(String examTypeCode);
}
