package com.sescam.radiodiagnostics.common.analytics;

import java.util.Optional;

/** Outbound policy port determining whether an actor is restricted to a specific location scope (UC-AAD-06 A3). */
public interface ReportScopePolicyGateway {

    Optional<String> authorizedLocationFor(String actorId, String actorRole);
}
