package com.sescam.radiodiagnostics.client.demo;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class DemoActorFilterTest {

    private static final DemoActors ACTORS = new DemoActors("adm-1:ADMISSIONS_STAFF, dr-1:PHYSICIAN", "adm-1");

    private static HttpServletRequest run(DemoActors actors, MockHttpServletRequest request) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        new DemoActorFilter(actors).doFilter(request, new MockHttpServletResponse(), chain);
        return (HttpServletRequest) chain.getRequest();
    }

    @Test
    void usesTheDefaultActorWhenNothingWasChosen() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/executions/new");
        request.addHeader("Accept", "text/html");

        HttpServletRequest seen = run(ACTORS, request);

        assertThat(seen.getHeader("X-Actor-Id")).isEqualTo("adm-1");
        assertThat(seen.getHeader("x-actor-role")).isEqualTo("ADMISSIONS_STAFF");
        assertThat(Collections.list(seen.getHeaders("X-Actor-Role"))).containsExactly("ADMISSIONS_STAFF");
        assertThat(seen.getHeader("Accept")).isEqualTo("text/html");
        assertThat(Collections.list(seen.getHeaders("Accept"))).containsExactly("text/html");
        assertThat(Collections.list(seen.getHeaderNames())).contains("Accept", "X-Actor-Id", "X-Actor-Role");
    }

    @Test
    void usesTheActorChosenInTheSession() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/orders");
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(DemoActorFilter.SESSION_ID, "dr-1");
        session.setAttribute(DemoActorFilter.SESSION_ROLE, "PHYSICIAN");
        request.setSession(session);

        HttpServletRequest seen = run(ACTORS, request);

        assertThat(seen.getHeader("X-Actor-Id")).isEqualTo("dr-1");
        assertThat(seen.getHeader("X-Actor-Role")).isEqualTo("PHYSICIAN");
    }

    @Test
    void keepsHeadersTheRequestAlreadySends() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/orders");
        request.addHeader("X-Actor-Id", "tech-1");
        request.addHeader("X-Actor-Role", "RADIOLOGY_TECHNICIAN");

        assertThat(run(ACTORS, request)).isSameAs(request);
    }

    @Test
    void withoutDefaultOrChoiceTheRequestIsUnchanged() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/orders");
        request.setSession(new MockHttpSession());

        HttpServletRequest seen = run(new DemoActors("dr-1:PHYSICIAN", ""), request);

        assertThat(seen).isSameAs(request);
        assertThat(seen.getHeader("X-Actor-Id")).isNull();
    }
}
