package com.sescam.radiodiagnostics.server.communication;

import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
import com.sescam.radiodiagnostics.common.communication.NotificationService;
import com.sescam.radiodiagnostics.common.communication.UnauthorizedNotificationAccessException;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * REST API for UC-PAT-03: Notify Patient (C8 v1.0.0).
 */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationRestController {

    private final NotificationService notificationService;
    private final AccessControlService accessControlService;

    public NotificationRestController(NotificationService notificationService,
                                      AccessControlService accessControlService) {
        this.notificationService = notificationService;
        this.accessControlService = accessControlService;
    }

    @GetMapping("/my")
    public ResponseEntity<List<NotificationDTO>> listMyNotifications(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(notificationService.listPatientInbox(actorId, actorId, actorRole));
    }

    @GetMapping("/my/{id}")
    public ResponseEntity<NotificationDTO> getMyNotification(
            @PathVariable("id") String id,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(notificationService.getNotification(id, actorId, actorRole));
    }

    @PostMapping("/my/{id}/read")
    public ResponseEntity<NotificationDTO> markAsRead(
            @PathVariable("id") String id,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(notificationService.markAsRead(id, actorId, actorRole));
    }

    @PostMapping("/reminders/dispatch")
    public ResponseEntity<List<NotificationDTO>> dispatchDueReminders(
            @RequestParam(value = "asOf", required = false) Instant asOf,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        ensureStaffOrSystem(actorId, actorRole);
        return ResponseEntity.ok(notificationService.processDueReminders(asOf != null ? asOf : Instant.now()));
    }

    @PostMapping("/retry")
    public ResponseEntity<List<NotificationDTO>> retryFailed(
            @RequestParam(value = "asOf", required = false) Instant asOf,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        ensureStaffOrSystem(actorId, actorRole);
        return ResponseEntity.ok(notificationService.retryFailedNotifications(asOf != null ? asOf : Instant.now()));
    }

    @GetMapping("/channel-issues")
    public ResponseEntity<List<NotificationDTO>> listChannelIssues(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(notificationService.listChannelIssues(actorId, actorRole));
    }

    private void ensureStaffOrSystem(String actorId, String actorRole) {
        if (!accessControlService.canManageNotifications(actorId, actorRole)) {
            throw new UnauthorizedNotificationAccessException(
                    "Role '" + actorRole + "' is not allowed to manage notification dispatches.");
        }
    }
}
