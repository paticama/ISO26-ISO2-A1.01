package com.sescam.radiodiagnostics.common.security;

import static com.sescam.radiodiagnostics.common.security.Permission.*;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The initial roles of the system and the permissions each one grants (ADR-020). C1 (sescam-security) loads them
 * at start-up and from then on decides with the roles it stores. Role names are compared whole, never by substring
 * (#184).
 */
public final class StandardRoles {

    public static final String PATIENT = "PATIENT";
    public static final String ADMISSIONS_STAFF = "ADMISSIONS_STAFF";
    public static final String PHYSICIAN = "PHYSICIAN";
    public static final String RADIOLOGIST = "RADIOLOGIST";
    public static final String RADIOLOGY_TECHNICIAN = "RADIOLOGY_TECHNICIAN";
    public static final String MEDICAL_STAFF = "MEDICAL_STAFF";
    public static final String ADMINISTRATOR = "ADMINISTRATOR";
    public static final String SYSTEM_ADMINISTRATOR = "SYSTEM_ADMINISTRATOR";
    public static final String COMPLIANCE_REVIEWER = "COMPLIANCE_REVIEWER";
    /** Scheduled jobs of the server (UC-PAT-03 reminder runs). */
    public static final String SYSTEM = "SYSTEM";

    private static final Set<Permission> ADMIN_PERMISSIONS = EnumSet.of(MANAGE_CONFIGURATION,
            MANAGE_ROLES_AND_PERMISSIONS, VIEW_AUDIT_RECORDS, MANAGE_INTEGRATIONS, VIEW_USAGE_STATISTICS,
            MANAGE_NOTIFICATIONS, VIEW_SCHEDULES);

    private static final Map<String, Set<Permission>> PERMISSIONS = Map.ofEntries(
            Map.entry(PATIENT, EnumSet.of(MANAGE_OWN_APPOINTMENTS, CONSULT_DIAGNOSTIC_HISTORY, CONSULT_NOTIFICATIONS,
                    CONSULT_FOLLOW_UPS, REPORT_OWN_INCIDENTS)),
            Map.entry(ADMISSIONS_STAFF, EnumSet.of(MANAGE_PATIENTS, OPERATE_SCHEDULES, VIEW_SCHEDULES,
                    MANAGE_WAITLIST, VIEW_DAILY_WORKLIST, UPDATE_DAILY_WORKLIST, MANAGE_BOOKINGS,
                    GENERATE_OPERATIONAL_REPORTS, MANAGE_NOTIFICATIONS)),
            Map.entry(PHYSICIAN, EnumSet.of(ORDER_PROCEDURES, AUTHOR_DIAGNOSTIC_REPORTS, LOG_PROCEDURE_EXECUTION,
                    VIEW_DAILY_WORKLIST, VIEW_SCHEDULES)),
            Map.entry(RADIOLOGIST, EnumSet.of(AUTHOR_DIAGNOSTIC_REPORTS, LOG_PROCEDURE_EXECUTION,
                    VIEW_DAILY_WORKLIST, VIEW_SCHEDULES)),
            Map.entry(RADIOLOGY_TECHNICIAN, EnumSet.of(LOG_PROCEDURE_EXECUTION, VIEW_DAILY_WORKLIST, VIEW_SCHEDULES)),
            Map.entry(MEDICAL_STAFF, EnumSet.of(VIEW_DAILY_WORKLIST, VIEW_SCHEDULES)),
            Map.entry(ADMINISTRATOR, ADMIN_PERMISSIONS),
            Map.entry(SYSTEM_ADMINISTRATOR, ADMIN_PERMISSIONS),
            Map.entry(COMPLIANCE_REVIEWER, EnumSet.of(VIEW_AUDIT_RECORDS)),
            Map.entry(SYSTEM, EnumSet.of(MANAGE_NOTIFICATIONS)));

    private StandardRoles() {
    }

    /** All standard role names. */
    public static Set<String> names() {
        return PERMISSIONS.keySet();
    }

    /** Permissions granted by a standard role; empty for an unknown role. */
    public static Set<Permission> permissionsOf(String role) {
        if (role == null) {
            return Set.of();
        }
        Set<Permission> permissions = PERMISSIONS.get(normalize(role));
        return permissions == null ? Set.of() : Set.copyOf(permissions);
    }

    /** True if the standard role grants the permission. */
    public static boolean grants(String role, Permission permission) {
        return permission != null && permissionsOf(role).contains(permission);
    }

    /** Trims and upper-cases a role name; {@code null} stays {@code null}. */
    public static String normalize(String role) {
        return role == null ? null : role.trim().toUpperCase(Locale.ROOT);
    }
}
