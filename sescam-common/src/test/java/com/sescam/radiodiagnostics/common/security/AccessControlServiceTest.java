package com.sescam.radiodiagnostics.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AccessControlServiceTest {

    @Test
    @DisplayName("can() trims the actor and normalizes the role before asking C1")
    void normalizesBeforeAskingC1() {
        List<String> asked = new ArrayList<>();
        AccessControlService c1 = (actorId, role, permission) -> {
            asked.add(actorId + "/" + role + "/" + permission);
            return true;
        };

        assertThat(c1.canOrderProcedures(" dr-1 ", " physician ")).isTrue();
        assertThat(asked).containsExactly("dr-1/PHYSICIAN/ORDER_PROCEDURES");
    }

    @Test
    @DisplayName("Blank actors, blank roles and a missing permission are refused without asking C1")
    void blankInputIsRefused() {
        AccessControlService always = (actorId, role, permission) -> true;

        assertThat(always.can(null, "PHYSICIAN", Permission.ORDER_PROCEDURES)).isFalse();
        assertThat(always.can(" ", "PHYSICIAN", Permission.ORDER_PROCEDURES)).isFalse();
        assertThat(always.can("dr-1", null, Permission.ORDER_PROCEDURES)).isFalse();
        assertThat(always.can("dr-1", "  ", Permission.ORDER_PROCEDURES)).isFalse();
        assertThat(always.can("dr-1", "PHYSICIAN", null)).isFalse();
    }

    @Test
    @DisplayName("Each shortcut asks for its own permission")
    void shortcutsAskForTheirPermission() {
        List<Permission> asked = new ArrayList<>();
        AccessControlService c1 = (actorId, role, permission) -> asked.add(permission) && false;

        c1.canManageConfiguration("a", "r");
        c1.canManageIntegrations("a", "r");
        c1.canViewAuditRecords("a", "r");
        c1.canViewUsageStatistics("a", "r");
        c1.canManagePatients("a", "r");
        c1.canOperateSchedules("a", "r");
        c1.canManageWaitlist("a", "r");
        c1.canViewDailyWorklist("a", "r");
        c1.canUpdateDailyWorklist("a", "r");
        c1.canManageBookings("a", "r");
        c1.canGenerateOperationalReports("a", "r");
        c1.canOrderProcedures("a", "r");
        c1.canAuthorDiagnosticReports("a", "r");
        c1.canLogProcedureExecution("a", "r");
        c1.canManageOwnAppointments("a", "r");
        c1.canConsultDiagnosticHistory("a", "r");
        c1.canConsultNotifications("a", "r");
        c1.canManageNotifications("a", "r");
        c1.canConsultFollowUps("a", "r");
        c1.canReportOwnIncidents("a", "r");

        assertThat(asked).containsExactly(Permission.MANAGE_CONFIGURATION, Permission.MANAGE_INTEGRATIONS,
                Permission.VIEW_AUDIT_RECORDS, Permission.VIEW_USAGE_STATISTICS, Permission.MANAGE_PATIENTS,
                Permission.OPERATE_SCHEDULES, Permission.MANAGE_WAITLIST, Permission.VIEW_DAILY_WORKLIST,
                Permission.UPDATE_DAILY_WORKLIST, Permission.MANAGE_BOOKINGS, Permission.GENERATE_OPERATIONAL_REPORTS,
                Permission.ORDER_PROCEDURES, Permission.AUTHOR_DIAGNOSTIC_REPORTS, Permission.LOG_PROCEDURE_EXECUTION,
                Permission.MANAGE_OWN_APPOINTMENTS, Permission.CONSULT_DIAGNOSTIC_HISTORY,
                Permission.CONSULT_NOTIFICATIONS, Permission.MANAGE_NOTIFICATIONS, Permission.CONSULT_FOLLOW_UPS,
                Permission.REPORT_OWN_INCIDENTS);
    }

    @Test
    @DisplayName("Schedule operators may always view schedules")
    void operatorsMayViewSchedules() {
        AccessControlService onlyOperate = (actorId, role, permission) -> permission == Permission.OPERATE_SCHEDULES;

        assertThat(onlyOperate.canViewSchedules("adm-1", "ADMISSIONS_STAFF")).isTrue();
        assertThat(AccessControlService.standardRolesOnly().canViewSchedules("pat-1", "PATIENT")).isFalse();
    }

    @Test
    @DisplayName("standardRolesOnly decides from the standard role table, by whole role name (#184)")
    void standardRolesOnlyUsesWholeNames() {
        AccessControlService table = AccessControlService.standardRolesOnly();

        assertThat(table.canOrderProcedures("dr-1", "PHYSICIAN")).isTrue();
        assertThat(table.canOrderProcedures("dr-1", "NOT_A_PHYSICIAN")).isFalse();
        assertThat(table.canLogProcedureExecution("t-1", "RADIOLOGY_TECHNICIAN")).isTrue();
        assertThat(table.canLogProcedureExecution("t-1", "TECHNICIAN")).isFalse();
        assertThat(table.canManageConfiguration("a-1", "ADMIN")).isFalse();
    }
}
