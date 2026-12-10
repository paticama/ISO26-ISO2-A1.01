package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.UsageModule;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UsageModuleClassifierTest {

    private final UsageModuleClassifier classifier = new UsageModuleClassifier();

    @ParameterizedTest
    @CsvSource({
            "ROLE_CHANGED,SECURITY",
            "CONFIGURATION_PARAMETER_UPDATED,SECURITY",
            "AUDIT_ACCESS_DENIED,SECURITY",
            "AUDIT_RECORDS_QUERIED,SECURITY",
            "EXAM_TYPE_NOT_FOUND,CATALOGUE",
            "SCHEDULE_OPENED,SCHEDULES",
            "SCHEDULE_ACCESS_DENIED,SCHEDULES",
            "SLOT_RESERVED,SCHEDULES",
            "ORDER_CREATED,ORDERS",
            "ORDERS_TRACKING_VIEWED,ORDERS",
            "SURVEILLANCE_PLAN_CREATED,ORDERS",
            "BOOKING_CREATION_FAILED,ADMISSIONS",
            "APPOINTMENT_CANCELLED,ADMISSIONS",
            "APPOINTMENTS_VIEWED,ADMISSIONS",
            "WAITLIST_ENTRY_ADDED,ADMISSIONS",
            "WORKLIST_VIEWED,ADMISSIONS",
            "PATIENT_INCIDENT_SUBMITTED,COMMUNICATION",
            "PATIENT_INCIDENTS_VIEWED,COMMUNICATION",
            "NOTIFICATION_DELIVERED,COMMUNICATION",
            "PATIENT_REGISTERED,PATIENTS",
            "PATIENT_EHR_SYNC_FAILED,PATIENTS",
            "EXECUTION_RECORDED,DIAGNOSTICS",
            "PROCEDURE_ABORTED,DIAGNOSTICS",
            "DIAGNOSTIC_HISTORY_VIEWED,DIAGNOSTICS",
            "REPORT_FINALIZED,DIAGNOSTICS",
            "CLINICAL_INCIDENT_LOGGED,DIAGNOSTICS",
            "PACS_CONNECTION_FAILED,DIAGNOSTICS",
            "DICOM_STUDY_ACCESSED,DIAGNOSTICS",
            "INTEGRATION_CONNECTION_CHECKED,INTEGRATION",
            "CONNECTION_FAILED,INTEGRATION",
            "OPERATIONAL_REPORT_GENERATED,ANALYTICS",
            "USAGE_STATISTICS_GENERATED,ANALYTICS",
            "something_unknown,OTHER"
    })
    void realActionNamesLandInTheirModule(String action, UsageModule expected) {
        assertThat(classifier.moduleOf(action)).isEqualTo(expected);
    }

    @Test
    void matchingIgnoresCaseAndSurroundingSpaces() {
        assertThat(classifier.moduleOf(" order_created ")).isEqualTo(UsageModule.ORDERS);
    }

    @Test
    void nullAndBlankAreOther() {
        assertThat(classifier.moduleOf(null)).isEqualTo(UsageModule.OTHER);
        assertThat(classifier.moduleOf("  ")).isEqualTo(UsageModule.OTHER);
    }
}
