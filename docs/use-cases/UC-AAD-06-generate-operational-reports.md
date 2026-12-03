# UC-AAD-06 – Generate Operational Reports (C10 v1.0.0)

## Use Case
- **UC:** `UC-AAD-06`
- **RF:** `FR-AAD-09`
- **Phase:** Late Construction
- **Iteration:** 4
- **Priority:** Low
- **Module:** `sescam-analytics` (C10, v1.0.0)
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#89](https://github.com/paticama/ISO26-ISO2-A1.01/issues/89)
- **Actor:** Admissions Staff
- **Secondary Actors:** System Administrator (system-wide reporting configuration and access management)
- **Description:** Enables Admissions Staff to generate operational reports on workload, occupancy, waiting times, cancellations, capacity, and booking outcomes within the permitted scope.
- **Preconditions:**
  1. Admissions Staff is authenticated and authorized.
  2. The reporting period and scope are valid.
  3. Schedule, booking, waitlist, and worklist data are available.
- **Postconditions:**
  1. The report is displayed or exported with its period and filters.
  2. Empty, incomplete, restricted, or failed results are explicitly identified.
  3. Source operational records remain unchanged and report access is auditable.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** Admissions Staff opens operational reporting and selects a report type.
  2. **[Client]** Admissions Staff selects the date range and permitted scope filters.
  3. **[Server]** The server validates authorization and calculates the requested operational metrics.
  4. **[Server]** The server returns metrics, period, filters, and data-quality status.
  5. **[Client]** The system displays the report and allows export in a supported format.
  6. **[Server]** The system records actor, filters, timestamp, and outcome.
- **Alternative / Exception Flows:**
  - **A1. No matching data [Server -> Client]:** An explicit empty result is returned with the selected period and filters.
  - **A2. Invalid filter [Client]:** The system highlights the invalid parameter and blocks generation.
  - **A3. Restricted data [Server]:** The result is limited to the actor's authorized scope and the restriction is recorded.
  - **A4. Export failure [Server -> Client]:** The failure is reported while the on-screen result is preserved when possible.
  - **A5. Reporting source unavailable [Server -> Client]:** The system returns `SERVICE_UNAVAILABLE` and does not present an incomplete report as complete.

## RADIT Disciplines
- [x] Requirements: Specify occupancy, waiting-time, cancellation, capacity, and booking reporting.
- [x] Analysis: [activity diagram](../diagrams/UC-AAD-06/uc-aad-06-activity.puml) (main flow + A1–A5), [analysis class diagram](../diagrams/UC-AAD-06/uc-aad-06-class-analysis.puml), and communication diagrams ([normal](../diagrams/UC-AAD-06/uc-aad-06-comm-normal.puml), [alternative A1–A5](../diagrams/UC-AAD-06/uc-aad-06-comm-alt.puml)).
- [x] Design: contracts in `sescam-common` (`common.analytics`); server [design class diagram](../diagrams/UC-AAD-06/uc-aad-06-class-design.puml) and [sequence diagram](../diagrams/UC-AAD-06/uc-aad-06-sequence-design.puml); client [design class diagram](../diagrams/UC-AAD-06/uc-aad-06-class-design-client.puml) and [sequence diagram](../diagrams/UC-AAD-06/uc-aad-06-sequence-design-client.puml).
- [x] Implementation: server slice (`sescam-analytics` 1.0.0: `OperationalReportServiceImpl`, `OperationalMetricsCalculator`, `OperationalReportRules`, `DefaultReportScopePolicyGateway`, `CsvJsonReportExporter`; `OperationalReportRestController`, `OperationalReportExceptionHandler`, `OperationalReportingDataAdapter`, `AnalyticsWiringConfig` in `sescam-server-app`) and client slice (`OperationalReportViewController`, `OperationalReportForm`, `HttpOperationalReportApiClient`, `reports/operational.html` in `sescam-client-app`).
- [x] Testing: JUnit 5 + Mockito + MockMvc (`AnalyticsContractsTest` in `sescam-common`, `OperationalReportServiceImplTest` in `sescam-analytics`, `OperationalReportRestControllerTest` in `sescam-server-app`, and `OperationalReportFormTest` / `HttpOperationalReportApiClientTest` / `OperationalReportViewControllerTest` in `sescam-client-app`).

## Contracts and Interfaces
- `com.sescam.radiodiagnostics.common.analytics.OperationalReportService` (C10 v1.0.0): `generateReport(OperationalReportRequestDTO)`, `exportReport(OperationalReportRequestDTO, ReportExportFormat)`
- Outbound ports: `OperationalDataGateway` (read-only C3/C5 snapshots), `ReportScopePolicyGateway` (A3 location scope), `ReportExporterGateway` (CSV/JSON), `AccessControlService.canGenerateOperationalReports` (Admissions Staff only; System Administrator separate), `AuditService`
- DTOs & enums: `OperationalReportRequestDTO`, `OperationalReportDTO`, `OperationalMetricDTO`, `OperationalBreakdownRowDTO`, `ExportedReportDTO`, `OperationalReportType`, `ReportExportFormat`, `ReportDataQualityStatus`, `OperationalReportErrorCode`
- Exceptions: `UnauthorizedReportAccessException` (403), `InvalidReportFilterException` (400, A2), `ReportExportException` (502, A4), `ReportingSourceUnavailableException` (503, A5)
- REST API (`sescam-server-app`): `GET /api/v1/reports/operational`, `GET /api/v1/reports/operational/export`
- Client UI (`sescam-client-app`): `GET /operational-reports`, `GET /operational-reports/export`
- Diagrams: [`docs/diagrams/UC-AAD-06/`](../diagrams/UC-AAD-06/)

## Acceptance Criteria
- [x] Admissions Staff can generate permitted operational reports within the authorized scope.
- [x] The date range and filters are visible in every result.
- [x] Empty, invalid, restricted, and failed results are explicit.
- [x] Reports do not mutate patients, schedules, bookings, waitlist entries, or worklists.
- [x] Report access and export activity are auditable.
- [x] System Administrator report configuration remains separate from operational report generation.

## Decisions (DECISIONS.md)
- See [DECISIONS.md](../../DECISIONS.md).
- Requirements meeting minutes remain neutral until a confirmed link is available.

## Effort Estimation
- **Estimated effort without AI:** 10 hours
- **Estimated effort with AI (Copilot):** 5 hours
- **Estimated effort with AI + 25% safety margin:** 6.25 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
