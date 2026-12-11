package com.sescam.radiodiagnostics.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StandardRolesTest {

    @Test
    @DisplayName("Every standard role grants at least one permission")
    void everyRoleGrantsSomething() {
        assertThat(StandardRoles.names()).hasSize(10);
        for (String role : StandardRoles.names()) {
            assertThat(StandardRoles.permissionsOf(role)).as(role).isNotEmpty();
        }
    }

    @Test
    @DisplayName("Patients only reach their own data; staff permissions are split by use case")
    void permissionsPerRole() {
        assertThat(StandardRoles.permissionsOf(StandardRoles.PATIENT)).containsExactlyInAnyOrder(
                Permission.MANAGE_OWN_APPOINTMENTS, Permission.CONSULT_DIAGNOSTIC_HISTORY,
                Permission.CONSULT_NOTIFICATIONS, Permission.CONSULT_FOLLOW_UPS, Permission.REPORT_OWN_INCIDENTS);
        assertThat(StandardRoles.grants("PHYSICIAN", Permission.ORDER_PROCEDURES)).isTrue();
        assertThat(StandardRoles.grants("RADIOLOGIST", Permission.ORDER_PROCEDURES)).isFalse();
        assertThat(StandardRoles.grants("ADMISSIONS_STAFF", Permission.MANAGE_BOOKINGS)).isTrue();
        assertThat(StandardRoles.grants("SYSTEM_ADMINISTRATOR", Permission.MANAGE_BOOKINGS)).isFalse();
        assertThat(StandardRoles.grants("COMPLIANCE_REVIEWER", Permission.VIEW_AUDIT_RECORDS)).isTrue();
        assertThat(StandardRoles.grants("COMPLIANCE_REVIEWER", Permission.VIEW_USAGE_STATISTICS)).isFalse();
        assertThat(StandardRoles.grants("SYSTEM", Permission.MANAGE_NOTIFICATIONS)).isTrue();
    }

    @Test
    @DisplayName("Role names are trimmed and compared whole, ignoring case; unknown or null roles grant nothing")
    void wholeNamesOnly() {
        assertThat(StandardRoles.grants(" physician ", Permission.ORDER_PROCEDURES)).isTrue();
        assertThat(StandardRoles.grants("CHIEF_PHYSICIAN", Permission.ORDER_PROCEDURES)).isFalse();
        assertThat(StandardRoles.permissionsOf(null)).isEmpty();
        assertThat(StandardRoles.grants("PHYSICIAN", null)).isFalse();
        assertThat(StandardRoles.normalize(null)).isNull();
    }
}
