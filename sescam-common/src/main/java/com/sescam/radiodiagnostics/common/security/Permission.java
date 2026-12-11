package com.sescam.radiodiagnostics.common.security;

/**
 * Permissions that modules ask C1 (sescam-security) for, instead of comparing role names (#184, ADR-020).
 * The roles that grant each permission are stored in C1; {@link StandardRoles} is the initial set.
 */
public enum Permission {
    /** UC-ADM-01: system configurations and parameters. */
    MANAGE_CONFIGURATION,
    /** UC-ADM-02: role assignments of other users. */
    MANAGE_ROLES_AND_PERMISSIONS,
    /** UC-ADM-03: search the audit trail. */
    VIEW_AUDIT_RECORDS,
    /** UC-ADM-04: external integrations. */
    MANAGE_INTEGRATIONS,
    /** UC-ADM-05: global usage statistics. */
    VIEW_USAGE_STATISTICS,
    /** UC-AAD-01: patient records. */
    MANAGE_PATIENTS,
    /** UC-AAD-02: open, change and close schedules. */
    OPERATE_SCHEDULES,
    /** UC-AAD-02: consult schedules. */
    VIEW_SCHEDULES,
    /** UC-AAD-03: waitlist and priority. */
    MANAGE_WAITLIST,
    /** UC-AAD-04: consult the daily worklist. */
    VIEW_DAILY_WORKLIST,
    /** UC-AAD-04: change the status of worklist entries. */
    UPDATE_DAILY_WORKLIST,
    /** UC-AAD-05: book requested examinations. */
    MANAGE_BOOKINGS,
    /** UC-AAD-06: operational reports. */
    GENERATE_OPERATIONAL_REPORTS,
    /** UC-PHY-01, UC-PHY-03, UC-PHY-06: order procedures and follow their orders. */
    ORDER_PROCEDURES,
    /** UC-PHY-04: author and review diagnostic reports. */
    AUTHOR_DIAGNOSTIC_REPORTS,
    /** UC-PHY-05: log procedure execution and incidents. */
    LOG_PROCEDURE_EXECUTION,
    /** UC-PAT-01, UC-PAT-06: the patient's own appointments and surveys. */
    MANAGE_OWN_APPOINTMENTS,
    /** UC-PAT-02: the patient's own diagnostic history. */
    CONSULT_DIAGNOSTIC_HISTORY,
    /** UC-PAT-03: the patient's own notifications. */
    CONSULT_NOTIFICATIONS,
    /** UC-PAT-03: reminder runs and channel issues. */
    MANAGE_NOTIFICATIONS,
    /** UC-PAT-04: the patient's own follow-ups and guidelines. */
    CONSULT_FOLLOW_UPS,
    /** UC-PAT-05: the patient's own incident reports. */
    REPORT_OWN_INCIDENTS
}
