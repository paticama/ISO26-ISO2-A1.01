package com.sescam.radiodiagnostics.common.security;

/** Outbound port to C1 for verifying role-based permissions. */
public interface AccessControlService {

    boolean canManageConfiguration(String actorId, String role);

    default boolean canManageIntegrations(String actorId, String role) {
        return canManageConfiguration(actorId, role);
    }

    default boolean canManagePatients(String actorId, String role) {
        if (role == null || role.isBlank()) return false;
        String r = role.trim().toUpperCase();
        return r.contains("ADMISSION") || r.contains("ADMINISTRATIVE") || r.contains("RECEPTIONIST") || r.contains("ADMIN");
    }

    default boolean canOrderProcedures(String actorId, String role) {
        return role != null && role.trim().toUpperCase().contains("PHYSICIAN");
    }

    default boolean canLogProcedureExecution(String actorId, String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase();
        return r.contains("PHYSICIAN") || r.contains("RADIOLOGIST") || r.contains("TECHNICIAN");
    }

    default boolean canManageBookings(String actorId, String role) {
        if (actorId == null || actorId.isBlank() || role == null || role.isBlank()) return false;
        String r = role.trim().toUpperCase();
        return r.contains("ADMISSION") || r.contains("ADMINISTRATIVE") || r.contains("RECEPTIONIST");
    }

    default boolean canManageOwnAppointments(String actorId, String role) {
        return actorId != null && !actorId.isBlank()
                && role != null && role.trim().equalsIgnoreCase("PATIENT");
    }

    /** Admissions staff and authorized medical staff may consult the daily worklist. */
    default boolean canViewDailyWorklist(String actorId, String role) {
        if (actorId == null || actorId.isBlank() || role == null || role.isBlank()) return false;
        String r = role.trim().toUpperCase();
        return r.contains("ADMISSION") || r.contains("ADMINISTRATIVE") || r.contains("RECEPTIONIST")
                || r.contains("PHYSICIAN") || r.contains("RADIOLOGIST")
                || r.contains("MEDICAL") || r.contains("TECHNICIAN");
    }

    /** Operational status changes are restricted to admissions staff. */
    default boolean canUpdateDailyWorklist(String actorId, String role) {
        return canManageBookings(actorId, role);
    }

    default boolean canAuthorDiagnosticReports(String actorId, String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase();
        return r.contains("PHYSICIAN") || r.contains("RADIOLOGIST");
    }

    default boolean canConsultDiagnosticHistory(String actorId, String role) {
        return canManageOwnAppointments(actorId, role);
    }

    /**
     * UC-AAD-03: only admissions roles may view and operate the waitlist (confirm, correct priority, remove,
     * transfer). Physicians and System Administrators are refused (A5): the administrator configures the priority
     * policy, but does not operate the queue.
     */
    default boolean canManageWaitlist(String actorId, String role) {
        return canManageBookings(actorId, role);
    }

    /**
     * Checks whether the authenticated patient may consult their own portal notifications (UC-PAT-03).
     */
    default boolean canConsultNotifications(String actorId, String role) {
        return canManageOwnAppointments(actorId, role);
    }

    /**
     * Checks whether the authenticated patient may report incidents and follow their own (UC-PAT-05): only patients,
     * role name trimmed and compared ignoring case, the same rule as UC-PAT-01 ({@code canManageOwnAppointments}).
     * Whether a linked appointment or procedure is the patient's own is checked by C8 (A3).
     */
    default boolean canReportOwnIncidents(String actorId, String role) {
        return canManageOwnAppointments(actorId, role);
    }

    /**
     * Checks whether the authenticated patient may consult their own planned follow-ups and clinical guidelines (UC-PAT-04).
     */
    default boolean canConsultFollowUps(String actorId, String role) {
        return canManageOwnAppointments(actorId, role);
    }

    /**
     * Checks whether the authenticated staff/system actor may trigger reminder runs or inspect channel issues (UC-PAT-03).
     */
    default boolean canManageNotifications(String actorId, String role) {
        if (actorId == null || actorId.isBlank() || role == null || role.isBlank()) {
            return false;
        }
        String r = role.trim().toUpperCase();
        return r.contains("ADMIN") || r.contains("ADMISSION") || r.contains("ADMINISTRATIVE")
                || r.contains("RECEPTIONIST") || r.equals("SYSTEM");
    }

    /**
     * UC-AAD-06: only Admissions Staff roles may generate and export operational reports.
     * System Administrator report configuration remains separate from operational report generation.
     */
    default boolean canGenerateOperationalReports(String actorId, String role) {
        return canManageBookings(actorId, role);
    }

    /**
     * UC-ADM-05: only System Administrators may generate and export global usage statistics. The role names are the
     * administrator roles of the audit access policy (UC-ADM-03), compared whole after trimming and ignoring case,
     * never by substring (#184). Compliance reviewers can search the audit trail but not these statistics.
     * Needs the C1 owner's approval.
     */
    default boolean canViewUsageStatistics(String actorId, String role) {
        if (actorId == null || actorId.isBlank() || role == null) {
            return false;
        }
        String r = role.trim().toUpperCase(java.util.Locale.ROOT);
        return r.equals("SYSTEM_ADMINISTRATOR") || r.equals("ADMINISTRATOR") || r.equals("ADMIN");
    }
}
