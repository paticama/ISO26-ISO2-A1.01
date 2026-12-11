package com.sescam.radiodiagnostics.client.demo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Demo users the client can act as until login (SSO) exists (#188, ADR-021). Read from
 * {@code sescam.client.demo-actors} ({@code id:ROLE, ...}); they must match {@code sescam.security.users} of the
 * server, which decides with the roles it stores. {@code sescam.client.default-actor} is the one used when the
 * user has not chosen another; empty means none.
 */
public class DemoActors {

    /** One demo user and the role it acts with. */
    public record DemoActor(String id, String role) {
    }

    private final List<DemoActor> actors;
    private final DemoActor defaultActor;

    public DemoActors(String spec, String defaultActorId) {
        this.actors = List.copyOf(parse(spec));
        String wanted = defaultActorId == null ? "" : defaultActorId.trim();
        this.defaultActor = wanted.isEmpty() ? null : find(wanted)
                .orElseThrow(() -> new IllegalArgumentException("Default actor '" + wanted
                        + "' is not in sescam.client.demo-actors"));
    }

    static List<DemoActor> parse(String spec) {
        List<DemoActor> result = new ArrayList<>();
        if (spec == null || spec.isBlank()) {
            return result;
        }
        for (String entry : spec.split(",")) {
            if (entry.isBlank()) {
                continue;
            }
            String[] parts = entry.split(":", 2);
            if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
                throw new IllegalArgumentException("Demo actor must be 'id:ROLE': " + entry.trim());
            }
            result.add(new DemoActor(parts[0].trim(), parts[1].trim().toUpperCase(Locale.ROOT)));
        }
        return result;
    }

    public List<DemoActor> all() {
        return actors;
    }

    public Optional<DemoActor> find(String id) {
        if (id == null) {
            return Optional.empty();
        }
        return actors.stream().filter(actor -> actor.id().equals(id.trim())).findFirst();
    }

    public Optional<DemoActor> defaultActor() {
        return Optional.ofNullable(defaultActor);
    }
}
