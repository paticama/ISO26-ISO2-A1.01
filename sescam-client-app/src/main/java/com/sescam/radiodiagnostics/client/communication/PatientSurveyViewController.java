package com.sescam.radiodiagnostics.client.communication;

import com.sescam.radiodiagnostics.common.communication.SurveyProcedureDTO;
import com.sescam.radiodiagnostics.common.communication.SurveyQuestionnaireDTO;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Patient portal views and form handling for UC-PAT-06 satisfaction surveys. */
@Controller
@RequestMapping("/surveys")
public class PatientSurveyViewController {

    static final String LIST_VIEW = "surveys/index";
    static final String QUESTIONNAIRE_VIEW = "surveys/questionnaire";
    static final String SUBMISSION_UNCERTAIN_MESSAGE = "We could not confirm whether your survey was received. "
            + "Refresh your pending surveys before trying again.";
    static final String ALREADY_SUBMITTED_MESSAGE = "This survey has already been submitted.";
    static final String NOT_AVAILABLE_MESSAGE = "This survey is no longer available or its answer window has expired.";

    private final PatientSurveyApiClient apiClient;

    public PatientSurveyViewController(PatientSurveyApiClient apiClient) {
        this.apiClient = apiClient;
    }

    @GetMapping
    public String list(@RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                       @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                       Model model) {
        model.addAttribute("surveys", List.of());
        if (!isPatient(actorId, actorRole)) {
            model.addAttribute("failure", "Sign in as a patient to view your surveys.");
            return LIST_VIEW;
        }
        try {
            List<SurveyProcedureDTO> surveys = apiClient.listPending(actorId, actorRole);
            model.addAttribute("surveys", surveys);
            model.addAttribute("empty", surveys.isEmpty());
        } catch (PatientSurveyClientException ex) {
            model.addAttribute("failure", ex.getMessage());
        }
        return LIST_VIEW;
    }

    @GetMapping("/{procedureId}")
    public String questionnaire(@PathVariable("procedureId") String procedureId,
                                @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                                @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                                Model model) {
        PatientSurveyForm form = new PatientSurveyForm();
        if (!isPatient(actorId, actorRole)) {
            return refuseQuestionnaire(model, form, "Sign in as a patient to answer a survey.");
        }
        try {
            SurveyQuestionnaireDTO questionnaire = apiClient.questionnaire(procedureId, actorId, actorRole);
            return showQuestionnaire(model, procedureId, form, questionnaire, Map.of(), null, true);
        } catch (PatientSurveyClientException ex) {
            return showUnavailable(model, procedureId, form, ex);
        }
    }

    @PostMapping("/{procedureId}")
    public String submit(@PathVariable("procedureId") String procedureId,
                         @ModelAttribute("form") PatientSurveyForm form,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
                         Model model, RedirectAttributes redirect) {
        if (!isPatient(actorId, actorRole)) {
            return refuseQuestionnaire(model, form, "Sign in as a patient to answer a survey.");
        }

        SurveyQuestionnaireDTO questionnaire;
        try {
            questionnaire = apiClient.questionnaire(procedureId, actorId, actorRole);
        } catch (PatientSurveyClientException ex) {
            return showUnavailable(model, procedureId, form, ex);
        }

        Map<String, String> errors = form.validate(questionnaire);
        if (!errors.isEmpty()) {
            return showQuestionnaire(model, procedureId, form, questionnaire, errors, null, true);
        }
        try {
            apiClient.submit(form.toPayload(procedureId, questionnaire), actorId, actorRole);
            redirect.addFlashAttribute("success", "Thank you. Your survey response has been submitted.");
            return "redirect:/surveys";
        } catch (PatientSurveyClientException ex) {
            return handleSubmissionFailure(model, procedureId, form, questionnaire, ex);
        }
    }

    private String handleSubmissionFailure(Model model, String procedureId, PatientSurveyForm form,
                                           SurveyQuestionnaireDTO questionnaire,
                                           PatientSurveyClientException ex) {
        return switch (ex.getKind()) {
            case INVALID_ANSWERS -> {
                Map<String, String> errors = new LinkedHashMap<>();
                String failure = null;
                for (String field : ex.getInvalidFields()) {
                    if (field.startsWith("ratings.")) {
                        String questionId = field.substring("ratings.".length());
                        boolean knownQuestion = questionnaire.questions().stream()
                                .anyMatch(question -> question.questionId().equals(questionId));
                        if (knownQuestion) {
                            errors.put(questionId, "This answer was not accepted.");
                        } else {
                            errors.put("ratings", "The questionnaire changed. Reload the survey and try again.");
                        }
                    } else if ("ratings".equals(field)) {
                        errors.put("ratings", "Review the answers and try again.");
                    } else {
                        failure = ex.getMessage();
                    }
                }
                if (errors.isEmpty() && failure == null) {
                    failure = ex.getMessage();
                }
                yield showQuestionnaire(model, procedureId, form, questionnaire, errors, failure, true);
            }
            case ALREADY_SUBMITTED -> showUnavailable(model, procedureId, form, ex);
            case NOT_AVAILABLE -> showUnavailable(model, procedureId, form, ex);
            case FORBIDDEN -> showQuestionnaire(model, procedureId, form, questionnaire, Map.of(), ex.getMessage(), false);
            case SERVER_UNREACHABLE, FAILED -> showQuestionnaire(model, procedureId, form, questionnaire, Map.of(),
                    SUBMISSION_UNCERTAIN_MESSAGE, false);
        };
    }

    private String showUnavailable(Model model, String procedureId, PatientSurveyForm form,
                                   PatientSurveyClientException ex) {
        String message = switch (ex.getKind()) {
            case ALREADY_SUBMITTED -> ALREADY_SUBMITTED_MESSAGE;
            case NOT_AVAILABLE -> NOT_AVAILABLE_MESSAGE;
            default -> ex.getMessage();
        };
        return showQuestionnaire(model, procedureId, form, null, Map.of(), message, false);
    }

    private String refuseQuestionnaire(Model model, PatientSurveyForm form, String message) {
        return showQuestionnaire(model, null, form, null, Map.of(), message, false);
    }

    private String showQuestionnaire(Model model, String procedureId, PatientSurveyForm form,
                                    SurveyQuestionnaireDTO questionnaire,
                                    Map<String, String> errors, String failure, boolean canSubmit) {
        model.addAttribute("form", form);
        model.addAttribute("procedureId", procedureId);
        model.addAttribute("questionnaire", questionnaire);
        model.addAttribute("errors", errors);
        model.addAttribute("failure", failure);
        model.addAttribute("canSubmit", canSubmit);
        model.addAttribute("available", questionnaire != null);
        return QUESTIONNAIRE_VIEW;
    }

    private static boolean isPatient(String actorId, String actorRole) {
        return actorId != null && !actorId.isBlank()
                && actorRole != null && "PATIENT".equalsIgnoreCase(actorRole.trim());
    }
}
