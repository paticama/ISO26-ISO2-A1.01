# UC-PHY-06 – Consult Operational Metrics on Orders (C10 v1.2.0)

## Use Case
- **UC:** `UC-PHY-06`
- **RF:** `FR-PHY-18`, `FR-PHY-19`, `FR-PHY-20`
- **Phase:** Late Construction
- **Iteration:** 4
- **Module:** `sescam-analytics` (C10, v1.2.0)
- **Priority:** Low (ISO/IEC/IEEE 29148:2018)
- **UML Relationships:**
  - None
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#24](https://github.com/paticama/ISO26-ISO2-A1.01/issues/24)
- **Actor:** Physician
- **Secondary Actors:** —
- **Description:** Enables the physician to consult analytical and operational metrics regarding their prescribed orders, including patient waiting times, equipment utilization, and follow-up protocol adherence.
- **Preconditions:**
  1. The physician is authenticated in the system via SSO.
- **Postconditions:**
  1. The system computes and displays analytical reports and operational metrics.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** The physician navigates to the operational analytics section.
  2. **[Client]** The physician defines filter parameters (date range, modality, procedure type, priority tier).
  3. **[Server]** The system calculates metrics associated with the physician's orders:
     - Patient waiting times (prescription to execution, execution to report).
     - Technical resource utilization across imaging modalities and rooms.
     - Adherence percentage for periodic follow-up surveillance protocols.
  4. **[Client]** Renders summary indicator cards and interactive charts.
- **Alternative / Exception Flows:**
  - **3a. No data matching criteria [Server -> Client]:** The system informs the physician that no order records match the specified query filters.

## RADIT Disciplines
- [x] Requirements: Specify metrics computation (waiting times, utilization, surveillance adherence).
- [x] Analysis: [activity diagram](../diagrams/UC-PHY-06/uc-phy-06-activity.puml) (main flow and 3a), [analysis class diagram](../diagrams/UC-PHY-06/uc-phy-06-class-analysis.puml) (C10 owns no entity and only reads: orders and their tracking history and surveillance plans in C4, bookings in C5, room capacity in C3, audit in C1) and communication diagrams ([normal](../diagrams/UC-PHY-06/uc-phy-06-comm-normal.puml), [3a, no data](../diagrams/UC-PHY-06/uc-phy-06-comm-alt.puml)).
- [x] Design: query interface and DTOs in `sescam-common` (see Contracts below); server [design class diagram](../diagrams/UC-PHY-06/uc-phy-06-class-design.puml) and [sequence diagram](../diagrams/UC-PHY-06/uc-phy-06-sequence-design.puml); client [design class diagram](../diagrams/UC-PHY-06/uc-phy-06-client-class-design.puml) and [sequence diagram](../diagrams/UC-PHY-06/uc-phy-06-client-sequence-design.puml).
- [x] Implementation: server slice (`sescam-analytics` 1.2.0 + `OperationalMetricsRestController`, `GET /api/v1/analytics/order-metrics` and `/export`) and client slice (`sescam-client-app`: `/analytics/order-metrics` with summary cards, waiting times, charts per modality and per room, follow-up adherence, empty state and CSV/JSON download).
- [x] Testing: JUnit 5 + Mockito, one test per acceptance criterion and per alternative flow, JaCoCo ≥ 80% (analytics module 96.6%, UC-PHY-06 server classes 99.5%, client classes 99%).

## Contracts and Interfaces
- `Metrics interface:` `com.sescam.radiodiagnostics.common.analytics.OperationalMetricsService` (C10): `consultOrderMetrics(MetricsFilterDTO)` and `exportOrderMetrics(MetricsFilterDTO, ReportExportFormat)` (CSV or JSON summary, aggregated values only). Only physicians (`AccessControlService.canOrderProcedures`, the same rule as UC-PHY-01, so no change in C1), and only over the orders and plans they prescribed. Every consultation, refusal and export is audited.
- DTOs in `common.analytics`: `MetricsFilterDTO` (date range of at most 366 days, modality, procedure type, priority tier), `OperationalMetricsDTO` (data status, volumes, pending report backlog, waiting times, workload per modality, resource utilization, follow-up adherence), `WaitingTimeMetricDTO`, `ModalityWorkloadDTO`, `ResourceUtilizationDTO`, `FollowUpAdherenceDTO`. Errors reuse the UC-AAD-06 exceptions: `UnauthorizedReportAccessException` (403), `InvalidReportFilterException` (400), `ReportingSourceUnavailableException` (503), `ReportExportException` (502).
- Data port: `OrderMetricsDataGateway` (`OrderMetricsSnapshotDTO`, `FollowUpSnapshotDTO`), implemented in the server app by `OrderMetricsDataAdapter` over the C4 and C5 repositories (read only). Room capacity reuses `OperationalDataGateway.readScheduleCapacity` of UC-AAD-06.
- Metric rules:
  - The date range selects the orders **prescribed** in it (volumes, backlog, waiting times, workload), the appointments **scheduled** in it (utilization) and the follow-ups **due** in it (adherence).
  - Waiting times in hours (sample, average, median, max) from the order tracking history of UC-PHY-03: prescription → first `EXECUTED`, first `EXECUTED` → first `REPORTED`, and prescription → report (turnaround).
  - Resource utilization per room: capacity without blocked slots, slots booked by anyone, appointments of the physician's orders, occupancy % and physician share %.
  - Follow-up adherence: a follow-up is due when its due date is in the range and not after today, and it was not cancelled; it is adhered when admissions booked it within ±14 days of the due date (or it is `SCHEDULED`).
  - **Known limitation:** admissions (C5) can only book orders created through UC-PHY-01, and no order keeps the surveillance plan and follow-up it fulfils, so no booking can be linked to a follow-up yet. Until C4 and C5 agree on that link, `OrderMetricsDataGateway.followUpBookingsTracked()` is `false` and adherence is reported as **not available** (`FollowUpAdherenceDTO.available = false`, with a note), never as 0%. Due and upcoming follow-ups are still counted.
  - 3a: when no order, appointment or follow-up matches, the server answers 200 with `dataStatus = EMPTY` and a `NO_DATA:` message, not an error.

## Acceptance Criteria
- [x] Metrics calculated correctly across specified date ranges and modalities (`OrderMetricsCalculatorTest`, `OperationalMetricsRestControllerTest`).
- [x] Empty state handled gracefully when no records match filter criteria (`OperationalMetricsServiceImplTest`, `OperationalMetricsRestControllerTest`, `OperationalMetricsViewControllerTest`).

## Decisions (DECISIONS.md)
- Complies with **ADR-003** and **ADR-009** (Product Quality).

## Effort Estimation
- **Estimated effort without AI:** 6 hours
- **Estimated effort with AI (Copilot):** 2 hours
- **Estimated effort with AI + 25% safety margin:** 2.5 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
