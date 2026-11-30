package com.sescam.radiodiagnostics.common.security;

/**
 * Outbound port to C1 (sescam-security) for verifying role-based permissions (UC-ADM-02).
 */
public interface AccessControlService {

    /** Checks whether the authenticated user has permission to manage system configurations. */
    boolean canManageConfiguration(String actorId, String role);

    /** Checks whether the authenticated user may view and change the external integrations (UC-ADM-04). */
    default boolean canManageIntegrations(String actorId, String role) {
        return canManageConfiguration(actorId, role);
    }

    /** Checks admissions staff and administrator access to patient records (UC-AAD-01). */
    default boolean canManagePatients(String actorId, String role) {
        if (role == null || role.isBlank()) return false;
        String r = role.trim().toUpperCase();
        return r.contains("ADMISSION") || r.contains("ADMINISTRATIVE") || r.contains("RECEPTIONIST") || r.contains("ADMIN");
    }

    /** Only physicians may order procedures. */
    default boolean canOrderProcedures(String actorId, String role) {
        return role != null && role.trim().toUpperCase().contains("PHYSICIAN");
    }

    /** Physicians and radiology staff may log procedure executions. */
    default boolean canLogProcedureExecution(String actorId, String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase();
        return r.contains("PHYSICIAN") || r.contains("RADIOLOGIST") || r.contains("TECHNICIAN");
    }

    /** Admissions staff may book, reschedule, or cancel; system administrators are deliberately excluded. */
    default boolean canManageBookings(String actorId, String role) {
        if (actorId == null || actorId.isBlank() || role == null || role.isBlank()) return false;
        String r = role.trim().toUpperCase();
        return r.contains("ADMISSION") || r.contains("ADMINISTRATIVE") || r.contains("RECEPTIONIST");
    }

    /** Patients may manage only their own appointments. */
    default boolean canManageOwnAppointments(String actorId, String role) {
        return actorId != null && !actorId.isBlank() && role != null && role.trim().equalsIgnoreCase("PATIENT");
    }

    /** Medical staff and admissions staff may consult today's operational worklist; administrators cannot. */
    default boolean canViewDailyWorklist(String actorId, String role) {
        if (actorId == null || actorId.isBlank() || role == null || role.isBlank()) return false;
        String r = role.trim().toUpperCase();
        return r.contains("ADMISSION") || r.contains("ADMINISTRATIVE") || r.contains("RECEPTIONIST")
                || r.contains("PHYSICIAN") || r.contains("MEDICAL") || r.contains("RADIOLOGIST")
                || r.contains("TECHNICIAN");
    }

    /** Only operational admissions roles may update worklist status. */
    default boolean canUpdateDailyWorklist(String actorId, String role) {
        return canManageBookings(actorId, role);
    }

    /** Physicians and radiologists may author diagnostic reports. */
    default boolean canAuthorDiagnosticReports(String actorId, String role) {
        if (role == null) return false;
        String r = role.trim().toUpperCase();
        return r.contains("PHYSICIAN") || r.contains("RADIOLOGIST");
    }

    /** Patients may consult their own diagnostic history. */
    default boolean canConsultDiagnosticHistory(String actorId, String role) {
        return canManageOwnAppointments(actorId, role);
    }
}
