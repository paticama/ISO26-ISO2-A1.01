package com.sescam.radiodiagnostics.client.demo;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;

/**
 * Gives every browser request an actor until login exists (#188). When the request has no {@code X-Actor-Id}
 * header, it adds {@code X-Actor-Id} and {@code X-Actor-Role} from the actor chosen on {@code /demo-actor} (kept in
 * the session) or, if none, from the default demo actor. The views keep reading the headers as before. A request
 * that already sends the headers is left as it is.
 */
public class DemoActorFilter extends OncePerRequestFilter {

    static final String ACTOR_ID = "X-Actor-Id";
    static final String ACTOR_ROLE = "X-Actor-Role";
    /** Session attributes holding the chosen actor. */
    static final String SESSION_ID = "sescam.demoActor.id";
    static final String SESSION_ROLE = "sescam.demoActor.role";

    private final DemoActors actors;

    public DemoActorFilter(DemoActors actors) {
        this.actors = actors;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String sentId = request.getHeader(ACTOR_ID);
        if (sentId != null && !sentId.isBlank()) {
            chain.doFilter(request, response);
            return;
        }
        HttpSession session = request.getSession(false);
        Object id = session == null ? null : session.getAttribute(SESSION_ID);
        Object role = session == null ? null : session.getAttribute(SESSION_ROLE);
        if (id instanceof String chosenId && role instanceof String chosenRole) {
            chain.doFilter(withActor(request, chosenId, chosenRole), response);
            return;
        }
        var fallback = actors.defaultActor();
        if (fallback.isPresent()) {
            chain.doFilter(withActor(request, fallback.get().id(), fallback.get().role()), response);
        } else {
            chain.doFilter(request, response);
        }
    }

    static HttpServletRequest withActor(HttpServletRequest request, String id, String role) {
        Map<String, String> added = Map.of(ACTOR_ID.toLowerCase(), id, ACTOR_ROLE.toLowerCase(), role);
        return new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                String value = added.get(name.toLowerCase());
                return value != null ? value : super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                String value = added.get(name.toLowerCase());
                return value != null ? Collections.enumeration(List.of(value)) : super.getHeaders(name);
            }

            @Override
            public Enumeration<String> getHeaderNames() {
                List<String> names = new ArrayList<>(Collections.list(super.getHeaderNames()));
                names.removeIf(name -> added.containsKey(name.toLowerCase()));
                names.add(ACTOR_ID);
                names.add(ACTOR_ROLE);
                return Collections.enumeration(names);
            }
        };
    }
}
