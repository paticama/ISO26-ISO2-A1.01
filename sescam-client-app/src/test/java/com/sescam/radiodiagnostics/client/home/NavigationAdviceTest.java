package com.sescam.radiodiagnostics.client.home;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.ui.ExtendedModelMap;

import static org.assertj.core.api.Assertions.assertThat;

class NavigationAdviceTest {

    private final NavigationAdvice advice = new NavigationAdvice();

    @Test
    void addsPathUserAndAreaOfTheRole() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/reports");
        request.addHeader("X-Actor-Id", "rad-1");
        request.addHeader("X-Actor-Role", "radiologist");
        ExtendedModelMap model = new ExtendedModelMap();

        advice.addNavigation(request, model);

        assertThat(model.getAttribute("navPath")).isEqualTo("/reports");
        assertThat(model.getAttribute("navActorId")).isEqualTo("rad-1");
        assertThat(model.getAttribute("navActorRole")).isEqualTo("RADIOLOGIST");
        assertThat(model.getAttribute("navActorRoleLabel")).isEqualTo("Radiologist");
        assertThat(model.getAttribute("navActorArea")).isEqualTo("radiology");
    }

    @Test
    void withoutUserEverythingIsEmpty() {
        ExtendedModelMap model = new ExtendedModelMap();

        advice.addNavigation(new MockHttpServletRequest("GET", "/"), model);

        assertThat(model.getAttribute("navActorId")).isEqualTo("");
        assertThat(model.getAttribute("navActorRoleLabel")).isEqualTo("");
        assertThat(model.getAttribute("navActorArea")).isEqualTo("");
    }

    @Test
    void medicalStaffBelongsToAdmissionsBecauseItOnlyReadsWorklistAndSchedules() {
        assertThat(NavigationAdvice.AREA_BY_ROLE.get("MEDICAL_STAFF")).isEqualTo("admissions");
    }

    @Test
    void roleLabelIsReadable() {
        assertThat(NavigationAdvice.roleLabel("RADIOLOGY_TECHNICIAN")).isEqualTo("Radiology technician");
    }
}
