package com.sescam.radiodiagnostics.client.admissions;

import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Admissions and medical-staff client view for consulting the current daily worklist. */
@Controller
@RequestMapping("/worklist")
public class WorklistViewController {

    static final String WORKLIST_VIEW = "worklists/index";
    private static final String ADMISSIONS_STAFF = "ADMISSIONS_STAFF";
    private static final String MEDICAL_STAFF = "MEDICAL_STAFF";

    private final BookingApiClient apiClient;

    public WorklistViewController(BookingApiClient apiClient) {
        this.apiClient = apiClient;
    }

    @GetMapping
    public String index(
            @ModelAttribute("form") WorklistForm form,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            Model model) {
        if (form.getDate() == null) {
            form.setDate(LocalDate.now());
        }
        model.addAttribute("form", form);
        model.addAttribute("statusOptions", BookingStatus.values());
        model.addAttribute("worklist", List.of());
        model.addAttribute("worklistCurrent", false);

        if (!hasWorklistRole(actorRole) || actorId.isBlank()) {
            model.addAttribute("accessDenied", true);
            model.addAttribute("failureMessage", "Sign in as authorized admissions or medical staff to consult the worklist.");
            return WORKLIST_VIEW;
        }

        Map<String, String> errors = form.validate();
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return WORKLIST_VIEW;
        }

        try {
            List<WorklistItemDTO> filtered = apiClient.listWorklist(form.getDate(), actorId, actorRole).stream()
                    .filter(form::matches)
                    .toList();
            model.addAttribute("worklist", filtered);
            // Mark current only after a successful server response; never present a failed fetch as fresh data.
            model.addAttribute("worklistCurrent", true);
        } catch (BookingClientException ex) {
            model.addAttribute("failure", ex);
            model.addAttribute("staleData", "STALE_WORKLIST_DATA".equals(ex.getCode()));
        }
        return WORKLIST_VIEW;
    }

    private static boolean hasWorklistRole(String actorRole) {
        return ADMISSIONS_STAFF.equals(actorRole) || MEDICAL_STAFF.equals(actorRole);
    }
}
