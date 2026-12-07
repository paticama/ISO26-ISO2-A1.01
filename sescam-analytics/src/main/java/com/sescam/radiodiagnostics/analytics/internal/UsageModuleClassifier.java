package com.sescam.radiodiagnostics.analytics.internal;

import com.sescam.radiodiagnostics.common.analytics.UsageModule;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Derives the module of an audited action from its name prefix (UC-ADM-05). Longer prefixes win, so
 * {@code PATIENT_INCIDENT_SUBMITTED} belongs to communication and {@code PATIENT_REGISTERED} to patients.
 */
public class UsageModuleClassifier {

    private static final Map<String, UsageModule> PREFIXES = new LinkedHashMap<>();

    static {
        // C1 security
        add(UsageModule.SECURITY, "ROLE_", "USER_", "AUDIT_", "CONFIGURATION_", "ACCESS_");
        // C2 catalogue
        add(UsageModule.CATALOGUE, "CATALOGUE_", "EXAM_TYPE_");
        // C3 schedules
        add(UsageModule.SCHEDULES, "SCHEDULE_", "SLOT_");
        // C4 orders (surveillance plans belong to orders)
        add(UsageModule.ORDERS, "ORDER_", "ORDERS_", "SURVEILLANCE_");
        // C5 admissions
        add(UsageModule.ADMISSIONS, "BOOKING_", "APPOINTMENT_", "APPOINTMENTS_", "WAITLIST_", "WORKLIST_");
        // C8 communication (before PATIENT_)
        add(UsageModule.COMMUNICATION, "PATIENT_INCIDENT_", "PATIENT_INCIDENTS_", "NOTIFICATION_");
        // C6 patients
        add(UsageModule.PATIENTS, "PATIENT_");
        // C7 diagnostics
        add(UsageModule.DIAGNOSTICS, "EXECUTION_", "PROCEDURE_", "DIAGNOSTIC_", "REPORT_", "CLINICAL_", "EHR_",
                "PACS_", "DICOM_");
        // C9 integration
        add(UsageModule.INTEGRATION, "INTEGRATION_", "CONNECTION_");
        // C10 analytics
        add(UsageModule.ANALYTICS, "OPERATIONAL_REPORT_", "USAGE_STATISTICS_");
    }

    private static void add(UsageModule module, String... prefixes) {
        for (String prefix : prefixes) {
            PREFIXES.put(prefix, module);
        }
    }

    public UsageModule moduleOf(String action) {
        if (action == null || action.isBlank()) {
            return UsageModule.OTHER;
        }
        String upper = action.trim().toUpperCase(Locale.ROOT);
        String bestPrefix = null;
        for (String prefix : PREFIXES.keySet()) {
            if (upper.startsWith(prefix) && (bestPrefix == null || prefix.length() > bestPrefix.length())) {
                bestPrefix = prefix;
            }
        }
        return bestPrefix == null ? UsageModule.OTHER : PREFIXES.get(bestPrefix);
    }
}
