package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.ReportScopePolicyGateway;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Default scope policy for operational reporting (UC-AAD-06 A3).
 * Actors without an explicit restriction can query all locations; actors registered in the
 * location-restriction map are constrained to their assigned location.
 */
public class DefaultReportScopePolicyGateway implements ReportScopePolicyGateway {

    private final Map<String, String> restrictedActors = new ConcurrentHashMap<>();

    public DefaultReportScopePolicyGateway() {
    }

    public DefaultReportScopePolicyGateway(Map<String, String> restrictedActors) {
        if (restrictedActors != null) {
            restrictedActors.forEach(this::restrictActorToLocation);
        }
    }

    public void restrictActorToLocation(String actorId, String locationId) {
        if (actorId != null && !actorId.isBlank() && locationId != null && !locationId.isBlank()) {
            restrictedActors.put(actorId.trim(), locationId.trim());
        }
    }

    @Override
    public Optional<String> authorizedLocationFor(String actorId, String actorRole) {
        if (actorId == null || actorId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(restrictedActors.get(actorId.trim()));
    }
}
