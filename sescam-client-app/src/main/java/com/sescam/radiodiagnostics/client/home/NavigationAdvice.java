package com.sescam.radiodiagnostics.client.home;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Locale;
import java.util.Map;

/**
 * Gives every page what the shared layout ({@code fragments/layout.html}) needs: the current path, to mark the
 * open page in the side menu, and the current demo user (headers added by the demo actor filter), to show who the
 * client acts as and which menu area belongs to that role.
 */
@ControllerAdvice
public class NavigationAdvice {

    /** Menu area of each role; a role not listed has no own area. */
    static final Map<String, String> AREA_BY_ROLE = Map.of(
            "ADMISSIONS_STAFF", "admissions",
            "PHYSICIAN", "physician",
            "MEDICAL_STAFF", "admissions",
            "RADIOLOGIST", "radiology",
            "RADIOLOGY_TECHNICIAN", "radiology",
            "PATIENT", "patient",
            "SYSTEM_ADMINISTRATOR", "administration",
            "COMPLIANCE_REVIEWER", "administration");

    @ModelAttribute
    public void addNavigation(HttpServletRequest request, Model model) {
        String role = valueOrEmpty(request.getHeader("X-Actor-Role")).toUpperCase(Locale.ROOT);
        model.addAttribute("navPath", valueOrEmpty(request.getRequestURI()));
        model.addAttribute("navActorId", valueOrEmpty(request.getHeader("X-Actor-Id")));
        model.addAttribute("navActorRole", role);
        model.addAttribute("navActorRoleLabel", roleLabel(role));
        model.addAttribute("navActorArea", AREA_BY_ROLE.getOrDefault(role, ""));
    }

    /** {@code RADIOLOGY_TECHNICIAN} becomes {@code Radiology technician}. */
    static String roleLabel(String role) {
        if (role.isEmpty()) {
            return "";
        }
        String words = role.replace('_', ' ').toLowerCase(Locale.ROOT);
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    private static String valueOrEmpty(String value) {
        return value == null ? "" : value.trim();
    }
}
