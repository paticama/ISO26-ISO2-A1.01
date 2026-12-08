package com.sescam.radiodiagnostics.common.analytics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;

/**
 * Workload of the physician's orders in one imaging modality (UC-PHY-06, chart "orders per modality").
 *
 * @param pendingReport executed orders still waiting for their report (backlog)
 */
public record ModalityWorkloadDTO(
        ModalityType modality,
        int orders,
        int executed,
        int reported,
        int cancelled,
        int pendingReport,
        double averagePrescriptionToReportHours
) {
}
