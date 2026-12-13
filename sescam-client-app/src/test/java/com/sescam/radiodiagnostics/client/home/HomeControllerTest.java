package com.sescam.radiodiagnostics.client.home;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs with the full client context, so the demo actor filter adds the current user. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "sescam.client.demo-actors=adm-1:ADMISSIONS_STAFF, dr-1:PHYSICIAN",
        "sescam.client.default-actor=adm-1"})
class HomeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void linksThePageOfEveryActor() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/patients\"")))
                .andExpect(content().string(containsString("href=\"/orders/new\"")))
                .andExpect(content().string(containsString("href=\"/executions/new\"")))
                .andExpect(content().string(containsString("href=\"/appointments\"")))
                .andExpect(content().string(containsString("href=\"/statistics/usage\"")))
                .andExpect(content().string(containsString("href=\"/demo-actor\"")));
    }

    @Test
    void showsTheCurrentDemoUser() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/demo-actor").session(session).param("actorId", "dr-1"));

        mockMvc.perform(get("/").session(session))
                .andExpect(content().string(containsString("<strong>dr-1</strong>")))
                .andExpect(content().string(containsString("PHYSICIAN")))
                .andExpect(content().string(not(containsString("id=\"no-actor\""))));
    }

    @Test
    void everyPageHasTheSharedMenuWithTheAreaOfTheRole() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/demo-actor").session(session).param("actorId", "dr-1"));

        mockMvc.perform(get("/demo-actor").session(session))
                .andExpect(content().string(containsString("href=\"/css/sescam.css\"")))
                .andExpect(content().string(containsString("class=\"app-sidebar\"")))
                .andExpect(content().string(containsString("class=\"nav-group mine\"")))
                .andExpect(content().string(containsString("<small>Physician</small>")));
    }

    @Test
    void servesTheSharedStylesheet() throws Exception {
        mockMvc.perform(get("/css/sescam.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(".app-sidebar")));
    }
}
