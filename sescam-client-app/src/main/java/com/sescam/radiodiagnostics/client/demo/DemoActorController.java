package com.sescam.radiodiagnostics.client.demo;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Locale;

/**
 * Lets the user choose which demo user the client acts as (#188). A patient registered during the demo has no
 * entry in the list: type its patient id and the role {@code PATIENT}. The server still checks the user holds the
 * role (ADR-021).
 */
@Controller
@RequestMapping("/demo-actor")
public class DemoActorController {

    static final String VIEW = "demo/actor";

    private final DemoActors actors;

    public DemoActorController(DemoActors actors) {
        this.actors = actors;
    }

    @GetMapping
    public String show(Model model,
                       @RequestHeader(value = DemoActorFilter.ACTOR_ID, defaultValue = "") String actorId,
                       @RequestHeader(value = DemoActorFilter.ACTOR_ROLE, defaultValue = "") String actorRole) {
        model.addAttribute("actors", actors.all());
        model.addAttribute("currentId", actorId);
        model.addAttribute("currentRole", actorRole);
        return VIEW;
    }

    @PostMapping
    public String choose(@RequestParam(value = "actorId", defaultValue = "") String actorId,
                         @RequestParam(value = "role", defaultValue = "") String role,
                         HttpSession session, RedirectAttributes redirect) {
        String id = actorId.trim();
        String chosenRole = role.isBlank()
                ? actors.find(id).map(DemoActors.DemoActor::role).orElse("")
                : role.trim().toUpperCase(Locale.ROOT);
        if (id.isEmpty() || chosenRole.isEmpty()) {
            redirect.addFlashAttribute("error", "Choose a demo user, or type a user id and its role.");
            return "redirect:/demo-actor";
        }
        session.setAttribute(DemoActorFilter.SESSION_ID, id);
        session.setAttribute(DemoActorFilter.SESSION_ROLE, chosenRole);
        redirect.addFlashAttribute("changed", true);
        return "redirect:/demo-actor";
    }
}
