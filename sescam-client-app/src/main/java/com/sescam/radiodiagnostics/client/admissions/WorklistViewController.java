package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Admissions and medical-staff client view for consulting and updating the operational worklist. */
@Controller
@RequestMapping("/worklist")
public class WorklistViewController {

    static final String WORKLIST_VIEW = "worklists/index";
    private final BookingApiClient apiClient;

    public WorklistViewController(BookingApiClient apiClient) { this.apiClient = apiClient; }

    @GetMapping
    public String index(@ModelAttribute("form") WorklistForm form,
                        @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                        @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                        @RequestParam(value = "updateError", required = false) String updateError,
                        Model model) {
        if (form.getDate() == null) form.setDate(LocalDate.now());
        if (!isBlank(updateError)) model.addAttribute("updateError", updateError);
        return showWorklist(form, actorId, actorRole, model);
    }

    @PostMapping("/{bookingId}/status")
    public String updateStatus(@PathVariable("bookingId") String bookingId,
                               @RequestParam("date") LocalDate date,
                               @RequestParam("status") String status,
                               @RequestParam("expectedVersion") long expectedVersion,
                               @RequestParam(value = "reason", required = false) String reason,
                               @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                               @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                               RedirectAttributes redirectAttributes) {
        String error = null;
        if (!canUpdateWorklist(actorId, actorRole)) {
            error = "Your role is not permitted to update worklist status.";
        } else {
            try {
                WorklistStatus requested = WorklistStatus.valueOf(status.trim().toUpperCase());
                apiClient.updateWorklistStatus(bookingId, requested, expectedVersion, reason, actorId, actorRole);
                redirectAttributes.addFlashAttribute("statusUpdated", true);
            } catch (IllegalArgumentException ex) {
                error = "Select a valid operational worklist status.";
            } catch (BookingClientException ex) {
                error = ex.getMessage();
                if ("INVALID_STATUS_TRANSITION".equals(ex.getCode())) {
                    error += " Permitted states are shown for each worklist entry.";
                } else if ("STALE_WORKLIST_DATA".equals(ex.getCode())) {
                    error += " Refresh the worklist before trying again.";
                }
            }
        }
        if (error != null) redirectAttributes.addAttribute("updateError", error);
        redirectAttributes.addAttribute("date", date.toString());
        return "redirect:/worklist";
    }

    private String showWorklist(WorklistForm form, String actorId, String actorRole, Model model) {
        model.addAttribute("form", form);
        model.addAttribute("statusOptions", WorklistStatus.values());
        model.addAttribute("worklist", List.of());
        model.addAttribute("worklistCurrent", false);
        model.addAttribute("canUpdateWorklist", canUpdateWorklist(actorId, actorRole));

        if (!canViewWorklist(actorId, actorRole)) {
            model.addAttribute("accessDenied", true);
            model.addAttribute("failureMessage", "Sign in with a role authorized by the worklist service to consult the worklist.");
            return WORKLIST_VIEW;
        }
        Map<String, String> errors = form.validate();
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return WORKLIST_VIEW;
        }
        try {
            List<WorklistItemDTO> items = apiClient.listWorklist(form.getDate(), form.getResourceId(),
                    form.getModality(), form.selectedStatus(), actorId, actorRole);
            model.addAttribute("worklist", items);
            model.addAttribute("worklistCurrent", true);
        } catch (BookingClientException ex) {
            model.addAttribute("failure", ex);
            model.addAttribute("staleData", "STALE_WORKLIST_DATA".equals(ex.getCode()));
        }
        return WORKLIST_VIEW;
    }

    /** Matches AccessControlService.canViewDailyWorklist, including its recognized role families. */
    static boolean canViewWorklist(String actorId, String actorRole) {
        if (isBlank(actorId) || isBlank(actorRole)) return false;
        String role = actorRole.trim().toUpperCase();
        return role.contains("ADMISSION") || role.contains("ADMINISTRATIVE") || role.contains("RECEPTIONIST")
                || role.contains("PHYSICIAN") || role.contains("RADIOLOGIST")
                || role.contains("MEDICAL") || role.contains("TECHNICIAN");
    }

    /** Matches canUpdateDailyWorklist -> canManageBookings on the server. */
    static boolean canUpdateWorklist(String actorId, String actorRole) {
        if (isBlank(actorId) || isBlank(actorRole)) return false;
        String role = actorRole.trim().toUpperCase();
        return role.contains("ADMISSION") || role.contains("ADMINISTRATIVE") || role.contains("RECEPTIONIST");
    }

    private static boolean isBlank(String value) { return value == null || value.isBlank(); }
}
