package com.sescam.radiodiagnostics.client.home;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

/**
 * Start page of the client: links to the page of every use case, grouped by actor, and the current demo user
 * (the headers are added by the demo actor filter).
 */
@Controller
public class HomeController {

    static final String VIEW = "home";

    @GetMapping("/")
    public String home(Model model,
                       @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                       @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        model.addAttribute("currentId", actorId);
        model.addAttribute("currentRole", actorRole);
        return VIEW;
    }
}
