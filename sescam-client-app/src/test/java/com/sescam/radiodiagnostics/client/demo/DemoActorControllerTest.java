package com.sescam.radiodiagnostics.client.demo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

/** Runs with the full client context, so the filter of {@link DemoActorConfig} is in place. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "sescam.client.demo-actors=adm-1:ADMISSIONS_STAFF, dr-1:PHYSICIAN",
        "sescam.client.default-actor=adm-1"})
class DemoActorControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void showsTheDefaultActorAndTheList() throws Exception {
        mockMvc.perform(get("/demo-actor"))
                .andExpect(content().string(containsString("id=\"current\"")))
                .andExpect(content().string(containsString("<strong>adm-1</strong>")))
                .andExpect(content().string(containsString("dr-1 (PHYSICIAN)")));
    }

    @Test
    void choosingAListedActorKeepsItForTheSession() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/demo-actor").session(session).param("actorId", "dr-1"))
                .andExpect(redirectedUrl("/demo-actor"))
                .andExpect(flash().attribute("changed", true))
                .andExpect(request().sessionAttribute(DemoActorFilter.SESSION_ROLE, "PHYSICIAN"));

        mockMvc.perform(get("/demo-actor").session(session))
                .andExpect(content().string(containsString("<strong>dr-1</strong>")));
    }

    @Test
    void anotherUserNeedsARole() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/demo-actor").session(session).param("actorId", "PAT-1").param("role", " patient "))
                .andExpect(request().sessionAttribute(DemoActorFilter.SESSION_ID, "PAT-1"))
                .andExpect(request().sessionAttribute(DemoActorFilter.SESSION_ROLE, "PATIENT"));

        mockMvc.perform(post("/demo-actor").param("actorId", "PAT-2").param("role", ""))
                .andExpect(flash().attribute("error", "Choose a demo user, or type a user id and its role."));
        mockMvc.perform(post("/demo-actor"))
                .andExpect(flash().attributeExists("error"));
    }
}
