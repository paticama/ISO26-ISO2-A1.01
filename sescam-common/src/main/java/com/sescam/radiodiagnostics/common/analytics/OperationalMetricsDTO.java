package com.sescam.radiodiagnostics.common.analytics;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Operational metrics on the physician's orders (UC-PHY-06, steps 3-4): summary indicators, waiting times, workload
 * per modality, resource utilization and surveillance adherence.
 *
 * @param dataStatus    {@link ReportDataQualityStatus#COMPLETE}, or {@link ReportDataQualityStatus#EMPTY} when no
 *                      order record matches the filters (3a)
 * @param statusMessage text for the physician; starts with {@code NO_DATA:} in the empty case
 * @param pendingReportBacklog executed orders still waiting for their report
 */
public record OperationalMetricsDTO(
        String metricsId,
        LocalDate fromDate,
        LocalDate toDate,
        ModalityType modality,
        String examTypeCode,
        PriorityLevel priority,
        String physicianId,
        ReportDataQualityStatus dataStatus,
        String statusMessage,
        int totalOrders,
        int executedOrders,
        int reportedOrders,
        int cancelledOrders,
        int pendingReportBacklog,
        WaitingTimeMetricDTO prescriptionToExecution,
        WaitingTimeMetricDTO executionToReport,
        WaitingTimeMetricDTO prescriptionToReport,
        List<ModalityWorkloadDTO> workloadByModality,
        List<ResourceUtilizationDTO> resourceUtilization,
        FollowUpAdherenceDTO followUpAdherence,
        Instant generatedAt
) {
    public OperationalMetricsDTO {
        workloadByModality = workloadByModality == null ? List.of() : List.copyOf(workloadByModality);
        resourceUtilization = resourceUtilization == null ? List.of() : List.copyOf(resourceUtilization);
    }

    /** True in the 3a case. Not named like a getter, so it is not serialized as a JSON property. */
    public boolean hasNoData() {
        return dataStatus == ReportDataQualityStatus.EMPTY;
    }
}
