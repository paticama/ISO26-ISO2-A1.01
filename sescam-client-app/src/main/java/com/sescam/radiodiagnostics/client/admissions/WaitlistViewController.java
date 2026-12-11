package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.security.Permission;
import com.sescam.radiodiagnostics.common.security.StandardRoles;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistSnapshotDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Admissions Staff view of UC-AAD-03 Manage Waitlist and Priority (see uc-aad-03-client-sequence-design).
 * Every action is a POST that redirects back to /waitlist with a message, so the queue is always reloaded
 * from the server after a change (positions are recalculated there).
 */
@Controller
@RequestMapping("/waitlist")
public class WaitlistViewController {

    static final String WAITLIST_VIEW = "waitlists/index";

    private final WaitlistApiClient apiClient;

    public WaitlistViewController(WaitlistApiClient apiClient) {
        this.apiClient = apiClient;
    }

    /**
     * Steps 1-3: receives the new pending requests (intake, POST) and shows the queue in order,
     * INCOMPLETE entries (A2) and rejected requests (A1).
     */
    @GetMapping
    public String index(@RequestParam(value = "modality", required = false) String modality,
                        @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                        @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                        Model model) {
        model.addAttribute("modality", modality == null ? "" : modality.trim());
        model.addAttribute("priorityOptions", PriorityLevel.values());
        model.addAttribute("entries", List.of());
        model.addAttribute("intakeIssues", List.of());

        // A5: the actions are hidden for other roles; the server check is the one that really counts.
        if (!canManageWaitlist(actorId, actorRole)) {
            model.addAttribute("accessDenied", true);
            return WAITLIST_VIEW;
        }
        try {
            // Step 2 (intake) first, as an explicit POST; then the read-only view of the queue.
            apiClient.receivePendingRequests(actorId, actorRole);
            WaitlistSnapshotDTO snapshot = apiClient.getWaitlist(modality, actorId, actorRole);
            model.addAttribute("entries", snapshot.entries());
            model.addAttribute("intakeIssues", snapshot.intakeIssues());
        } catch (WaitlistClientException ex) {
            model.addAttribute("failure", ex.getMessage());
            model.addAttribute("failureCode", ex.getCode());
        }
        return WAITLIST_VIEW;
    }

    /** Step 4: confirm a WAITING entry. */
    @PostMapping("/{entryId}/confirm")
    public String confirm(@PathVariable("entryId") String entryId,
                          @RequestParam("expectedVersion") long expectedVersion,
                          @RequestParam(value = "modality", required = false) String modality,
                          @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                          @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                          RedirectAttributes redirect) {
        runAction(redirect, actorId, actorRole, "Entry confirmed.",
                () -> apiClient.confirm(entryId, expectedVersion, actorId, actorRole));
        return redirectToWaitlist(redirect, modality);
    }

    /** A3: priority correction; priority and reason are checked before calling the server. */
    @PostMapping("/{entryId}/priority")
    public String correctPriority(@PathVariable("entryId") String entryId,
                                  @ModelAttribute WaitlistActionForm form,
                                  @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                                  @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                                  RedirectAttributes redirect) {
        Map<String, String> errors = form.validateCorrection();
        if (!errors.isEmpty()) {
            redirect.addFlashAttribute("actionError", String.join(" ", errors.values()));
        } else {
            runAction(redirect, actorId, actorRole, "Priority corrected.",
                    () -> apiClient.correctPriority(entryId, form.toCorrectionPayload(), actorId, actorRole));
        }
        return redirectToWaitlist(redirect, form.getModality());
    }

    /** Removal; the reason is checked before calling the server. */
    @PostMapping("/{entryId}/remove")
    public String remove(@PathVariable("entryId") String entryId,
                         @ModelAttribute WaitlistActionForm form,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                         RedirectAttributes redirect) {
        Map<String, String> errors = form.validateRemoval();
        if (!errors.isEmpty()) {
            redirect.addFlashAttribute("actionError", String.join(" ", errors.values()));
        } else {
            runAction(redirect, actorId, actorRole, "Entry removed from the waitlist.",
                    () -> apiClient.remove(entryId, form.toRemovalPayload(), actorId, actorRole));
        }
        return redirectToWaitlist(redirect, form.getModality());
    }

    /** Steps 6-7: transfer to booking (UC-AAD-05); A4 keeps the request waiting. */
    @PostMapping("/{entryId}/transfer")
    public String transfer(@PathVariable("entryId") String entryId,
                           @RequestParam("expectedVersion") long expectedVersion,
                           @RequestParam(value = "modality", required = false) String modality,
                           @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                           @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                           RedirectAttributes redirect) {
        WaitlistEntryDTO transferred = runAction(redirect, actorId, actorRole,
                "Request sent to booking with its priority.",
                () -> apiClient.transferToBooking(entryId, expectedVersion, actorId, actorRole));
        if (transferred != null) {
            redirect.addFlashAttribute("transferredOrderId", transferred.orderId());
        }
        return redirectToWaitlist(redirect, modality);
    }

    /**
     * Runs one server action and puts the result message (or the error) in the flash attributes.
     * Returns the updated entry, or null when the action was refused.
     */
    private WaitlistEntryDTO runAction(RedirectAttributes redirect, String actorId, String actorRole,
                                       String successMessage, Supplier<WaitlistEntryDTO> action) {
        if (!canManageWaitlist(actorId, actorRole)) {
            redirect.addFlashAttribute("actionError", "Your role is not permitted to manage the waitlist.");
            return null;
        }
        try {
            WaitlistEntryDTO result = action.get();
            redirect.addFlashAttribute("actionMessage", successMessage);
            return result;
        } catch (WaitlistClientException ex) {
            redirect.addFlashAttribute("actionError", explain(ex));
            return null;
        }
    }

    /** Server message plus a hint for the codes of the alternative flows. */
    static String explain(WaitlistClientException ex) {
        String hint = switch (ex.getCode() == null ? "" : ex.getCode()) {
            case "CAPACITY_UNAVAILABLE" -> " The request keeps waiting; its position is shown again below.";
            case "MISSING_PRIORITY" -> " Correct the priority first.";
            case "INVALID_REQUEST_STATE" -> " The waitlist has been reloaded with the current data.";
            case "UNAUTHORIZED_OPERATION" -> " The waitlist was not changed.";
            default -> "";
        };
        return ex.getMessage() + hint;
    }

    private static String redirectToWaitlist(RedirectAttributes redirect, String modality) {
        if (modality != null && !modality.isBlank()) {
            redirect.addAttribute("modality", modality.trim());
        }
        return "redirect:/waitlist";
    }

    /** Standard roles that grant MANAGE_WAITLIST (ADR-020); the server check in C1 is the one that counts. */
    static boolean canManageWaitlist(String actorId, String actorRole) {
        if (actorId == null || actorId.isBlank()) return false;
        return StandardRoles.grants(actorRole,
                Permission.MANAGE_WAITLIST);
    }
}
