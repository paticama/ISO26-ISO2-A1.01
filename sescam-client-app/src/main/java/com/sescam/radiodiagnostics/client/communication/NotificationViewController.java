package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

/** Patient portal notification inbox views for UC-PAT-03 (C8). */
@Controller
@RequestMapping("/notifications")
public class NotificationViewController {

    static final String INBOX_VIEW = "notifications/inbox";
    static final String DETAIL_VIEW = "notifications/detail";
    static final String CHANNEL_ISSUES_VIEW = "notifications/channel-issues";

    private final NotificationApiClient apiClient;

    public NotificationViewController(NotificationApiClient apiClient) {
        this.apiClient = apiClient;
    }

    @GetMapping
    public String inbox(@RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                        @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                        Model model) {
        if (!isPatient(actorId, actorRole)) {
            model.addAttribute("failure", "Sign in as a patient to view your notification inbox.");
            model.addAttribute("notifications", List.of());
            return INBOX_VIEW;
        }
        try {
            List<NotificationDTO> notifications = apiClient.listMyNotifications(actorId, actorRole);
            model.addAttribute("notifications", notifications);
            model.addAttribute("empty", notifications.isEmpty());
        } catch (NotificationClientException ex) {
            model.addAttribute("failure", ex.getMessage());
            model.addAttribute("notifications", List.of());
        }
        return INBOX_VIEW;
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable("id") String id,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                         Model model) {
        if (!isPatient(actorId, actorRole)) {
            model.addAttribute("failure", "Sign in as a patient to view notification details.");
            return DETAIL_VIEW;
        }
        try {
            NotificationDTO notification = apiClient.getNotification(id, actorId, actorRole);
            model.addAttribute("notification", notification);
        } catch (NotificationClientException ex) {
            model.addAttribute("failure", ex.getMessage());
        }
        return DETAIL_VIEW;
    }

    @PostMapping("/{id}/read")
    public String markAsRead(@PathVariable("id") String id,
                             @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                             @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                             RedirectAttributes redirect) {
        if (!isPatient(actorId, actorRole)) {
            redirect.addFlashAttribute("failure", "Sign in as a patient to update notification status.");
            return "redirect:/notifications/" + id;
        }
        try {
            apiClient.markAsRead(id, actorId, actorRole);
            redirect.addFlashAttribute("success", "Notification marked as read.");
        } catch (NotificationClientException ex) {
            redirect.addFlashAttribute("failure", ex.getMessage());
        }
        return "redirect:/notifications/" + id;
    }

    @GetMapping("/channel-issues")
    public String channelIssues(@RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                                @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                                Model model) {
        if (!isStaff(actorId, actorRole)) {
            model.addAttribute("failure", "Sign in as admissions or admin staff to view contact channel issues.");
            model.addAttribute("issues", List.of());
            return CHANNEL_ISSUES_VIEW;
        }
        try {
            List<NotificationDTO> issues = apiClient.listChannelIssues(actorId, actorRole);
            model.addAttribute("issues", issues);
            model.addAttribute("empty", issues.isEmpty());
        } catch (NotificationClientException ex) {
            model.addAttribute("failure", ex.getMessage());
            model.addAttribute("issues", List.of());
        }
        return CHANNEL_ISSUES_VIEW;
    }

    private static boolean isPatient(String actorId, String actorRole) {
        return actorId != null && !actorId.isBlank()
                && actorRole != null && actorRole.trim().equalsIgnoreCase("PATIENT");
    }

    private static boolean isStaff(String actorId, String actorRole) {
        if (actorId == null || actorId.isBlank() || actorRole == null || actorRole.isBlank()) {
            return false;
        }
        String r = actorRole.trim().toUpperCase();
        return r.contains("ADMIN") || r.contains("ADMISSION") || r.contains("ADMINISTRATIVE")
                || r.contains("RECEPTIONIST");
    }
}
