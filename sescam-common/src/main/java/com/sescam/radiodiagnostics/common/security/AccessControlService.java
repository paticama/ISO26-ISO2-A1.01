package com.sescam.radiodiagnostics.common.security;

/**
 * Outbound port to C1 (sescam-security) for role-based permissions (ADR-020, #181, #182, #184).
 *
 * <p>C1 implements {@link #isPermitted}: the actor must be an active user stored in C1 that holds the role it acts
 * with, and that role must grant the permission. The role a client sends (the {@code X-Actor-Role} header) is only
 * the role the actor <em>claims</em>; it is never enough on its own. The {@code canX} methods are shortcuts that name
 * the permission of each use case.
 */
@FunctionalInterface
public interface AccessControlService {

    /**
     * True if {@code actorId} is an active user in C1 that holds {@code role} (already normalized, see
     * {@link StandardRoles#normalize}) and that role grants {@code permission}.
     */
    boolean isPermitted(String actorId, String role, Permission permission);

    /**
     * Decision taken from {@link StandardRoles} alone, trusting the claimed role. Only for unit tests of modules
     * that do not depend on C1; the server always wires the C1 implementation.
     */
    static AccessControlService standardRolesOnly() {
        return (actorId, role, permission) -> StandardRoles.grants(role, permission);
    }

    /** Normalizes the arguments and asks {@link #isPermitted}; blank actors or roles are never permitted. */
    default boolean can(String actorId, String role, Permission permission) {
        if (actorId == null || actorId.isBlank() || role == null || role.isBlank() || permission == null) {
            return false;
        }
        return isPermitted(actorId.trim(), StandardRoles.normalize(role), permission);
    }

    default boolean canManageConfiguration(String actorId, String role) {
        return can(actorId, role, Permission.MANAGE_CONFIGURATION);
    }

    default boolean canManageIntegrations(String actorId, String role) {
        return can(actorId, role, Permission.MANAGE_INTEGRATIONS);
    }

    default boolean canViewAuditRecords(String actorId, String role) {
        return can(actorId, role, Permission.VIEW_AUDIT_RECORDS);
    }

    default boolean canViewUsageStatistics(String actorId, String role) {
        return can(actorId, role, Permission.VIEW_USAGE_STATISTICS);
    }

    default boolean canManagePatients(String actorId, String role) {
        return can(actorId, role, Permission.MANAGE_PATIENTS);
    }

    default boolean canOperateSchedules(String actorId, String role) {
        return can(actorId, role, Permission.OPERATE_SCHEDULES);
    }

    /** Operators can always view the schedules they operate. */
    default boolean canViewSchedules(String actorId, String role) {
        return can(actorId, role, Permission.VIEW_SCHEDULES) || canOperateSchedules(actorId, role);
    }

    default boolean canManageWaitlist(String actorId, String role) {
        return can(actorId, role, Permission.MANAGE_WAITLIST);
    }

    default boolean canViewDailyWorklist(String actorId, String role) {
        return can(actorId, role, Permission.VIEW_DAILY_WORKLIST);
    }

    default boolean canUpdateDailyWorklist(String actorId, String role) {
        return can(actorId, role, Permission.UPDATE_DAILY_WORKLIST);
    }

    default boolean canManageBookings(String actorId, String role) {
        return can(actorId, role, Permission.MANAGE_BOOKINGS);
    }

    default boolean canGenerateOperationalReports(String actorId, String role) {
        return can(actorId, role, Permission.GENERATE_OPERATIONAL_REPORTS);
    }

    default boolean canOrderProcedures(String actorId, String role) {
        return can(actorId, role, Permission.ORDER_PROCEDURES);
    }

    default boolean canAuthorDiagnosticReports(String actorId, String role) {
        return can(actorId, role, Permission.AUTHOR_DIAGNOSTIC_REPORTS);
    }

    default boolean canLogProcedureExecution(String actorId, String role) {
        return can(actorId, role, Permission.LOG_PROCEDURE_EXECUTION);
    }

    default boolean canManageOwnAppointments(String actorId, String role) {
        return can(actorId, role, Permission.MANAGE_OWN_APPOINTMENTS);
    }

    default boolean canConsultDiagnosticHistory(String actorId, String role) {
        return can(actorId, role, Permission.CONSULT_DIAGNOSTIC_HISTORY);
    }

    default boolean canConsultNotifications(String actorId, String role) {
        return can(actorId, role, Permission.CONSULT_NOTIFICATIONS);
    }

    default boolean canManageNotifications(String actorId, String role) {
        return can(actorId, role, Permission.MANAGE_NOTIFICATIONS);
    }

    default boolean canConsultFollowUps(String actorId, String role) {
        return can(actorId, role, Permission.CONSULT_FOLLOW_UPS);
    }

    default boolean canReportOwnIncidents(String actorId, String role) {
        return can(actorId, role, Permission.REPORT_OWN_INCIDENTS);
    }
}
