package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.common.communication.IncidentFormDataDTO;
import com.sescam.radiodiagnostics.common.communication.LinkableItemDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Patient portal views and form handling for UC-PAT-05 (submit an incident report). */
@Controller
@RequestMapping("/incidents")
public class PatientIncidentViewController {

    static final String NEW_VIEW = "incidents/new";
    static final String MINE_VIEW = "incidents/mine";
    static final String NOT_CONFIRMED_MESSAGE = "We could not confirm whether your report was received. "
            + "Check My incidents before sending it again.";
    static final String LINK_NOT_OWNED_MESSAGE = "You can only link your own appointments or procedures.";

    private final PatientIncidentApiClient apiClient;
    private final Clock clock;
    private final String emergencyPhone;
    private final String servicePhone;

    @Autowired
    public PatientIncidentViewController(PatientIncidentApiClient apiClient,
                                         @Value("${sescam.client.zone}") String zone,
                                         @Value("${sescam.client.emergency-phone:112}") String emergencyPhone,
                                         @Value("${sescam.client.service-phone:}") String servicePhone) {
        this(apiClient, Clock.system(ZoneId.of(zone)), emergencyPhone, servicePhone);
    }

    PatientIncidentViewController(PatientIncidentApiClient apiClient, Clock clock,
                                  String emergencyPhone, String servicePhone) {
        this.apiClient = apiClient;
        this.clock = clock;
        this.emergencyPhone = emergencyPhone;
        this.servicePhone = servicePhone == null || servicePhone.isBlank() ? null : servicePhone.trim();
    }

    @GetMapping("/new")
    public String newIncident(@RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                              @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                              Model model) {
        PatientIncidentForm form = new PatientIncidentForm();
        if (!isPatient(actorId, actorRole)) {
            return refuse(model, form, "Sign in as a patient to report an incident.");
        }
        prepare(model, form, actorId, actorRole);
        return NEW_VIEW;
    }

    @PostMapping
    public String submit(@ModelAttribute("form") PatientIncidentForm form,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                         Model model, RedirectAttributes redirect) {
        if (!isPatient(actorId, actorRole)) {
            return refuse(model, form, "Sign in as a patient to report an incident.");
        }
        Map<String, String> errors = form.validate(LocalDate.now(clock));
        if (!errors.isEmpty()) {
            prepare(model, form, actorId, actorRole);
            model.addAttribute("errors", errors);
            return NEW_VIEW;
        }
        try {
            PatientIncidentDTO created = apiClient.submit(form.toPayload(), actorId, actorRole);
            redirect.addFlashAttribute("success", "Incident received. Tracking number: " + created.trackingNumber());
            return "redirect:/incidents/mine";
        } catch (IncidentClientException ex) {
            prepare(model, form, actorId, actorRole);
            Map<String, String> serverErrors = new LinkedHashMap<>();
            switch (ex.getKind()) {
                case LINK_NOT_OWNED -> serverErrors.put("linkedItem", LINK_NOT_OWNED_MESSAGE);
                case INVALID_DATA -> {
                    for (String field : ex.getInvalidFields()) {
                        serverErrors.put(formField(field), "This value was not accepted.");
                    }
                    model.addAttribute("failure", ex.getMessage());
                }
                case FORBIDDEN -> model.addAttribute("failure", ex.getMessage());
                default -> {
                    model.addAttribute("failure", NOT_CONFIRMED_MESSAGE);
                    model.addAttribute("notConfirmed", true);
                }
            }
            model.addAttribute("errors", serverErrors);
            return NEW_VIEW;
        }
    }

    @GetMapping("/mine")
    public String mine(@RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                       @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                       Model model) {
        model.addAttribute("incidents", List.of());
        if (!isPatient(actorId, actorRole)) {
            model.addAttribute("failure", "Sign in as a patient to view your incident reports.");
            return MINE_VIEW;
        }
        try {
            List<PatientIncidentDTO> incidents = apiClient.listMine(actorId, actorRole);
            model.addAttribute("incidents", incidents);
            model.addAttribute("empty", incidents.isEmpty());
        } catch (IncidentClientException ex) {
            model.addAttribute("failure", ex.getMessage());
        }
        return MINE_VIEW;
    }

    private String refuse(Model model, PatientIncidentForm form, String message) {
        model.addAttribute("failure", message);
        model.addAttribute("form", form);
        model.addAttribute("canSubmit", false);
        model.addAttribute("showForm", false);
        return NEW_VIEW;
    }

    /** Puts the form, the select options and the notice data in the model. */
    private void prepare(Model model, PatientIncidentForm form, String actorId, String actorRole) {
        model.addAttribute("form", form);
        model.addAttribute("showForm", true);
        model.addAttribute("clinical", form.isClinicalConcern());
        model.addAttribute("emergencyPhone", emergencyPhone);
        model.addAttribute("servicePhone", servicePhone);
        model.addAttribute("errors", Map.of());
        try {
            IncidentFormDataDTO data = apiClient.formData(actorId, actorRole);
            model.addAttribute("categories", data.categories() == null ? List.<PatientIncidentCategory>of() : data.categories());
            model.addAttribute("items", data.recentItems() == null ? List.<LinkableItemDTO>of() : data.recentItems());
            model.addAttribute("canSubmit", true);
        } catch (IncidentClientException ex) {
            model.addAttribute("categories", Arrays.asList(PatientIncidentCategory.values()));
            model.addAttribute("items", List.of());
            model.addAttribute("failure", ex.getMessage());
            model.addAttribute("canSubmit", false);
        }
    }

    private static String formField(String serverField) {
        return "linkedItemType".equals(serverField) || "linkedItemId".equals(serverField) ? "linkedItem" : serverField;
    }

    private static boolean isPatient(String actorId, String actorRole) {
        return actorId != null && !actorId.isBlank() && actorRole != null && "PATIENT".equalsIgnoreCase(actorRole.trim());
    }
}
