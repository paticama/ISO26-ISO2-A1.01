# UC-ADM-05 – Generate Statistics & Usage Analytics (C10 v1.2.0)

## Use Case
- **UC:** `UC-ADM-05`
- **RF:** `FR-ADM-22`, `FR-ADM-23`, `FR-ADM-24`, `FR-ADM-25`, `FR-ADM-26`
- **Phase:** Late Construction
- **Iteration:** 4
- **Module:** `sescam-analytics` (C10, v1.2.0; planned as 1.1.0, see Dependency)
- **Priority:** Low
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#65](https://github.com/paticama/ISO26-ISO2-A1.01/issues/65)
- **Actor:** System administrator
- **Description:** Enables an authorized system administrator to generate and review global statistics and usage reports to understand system activity and adoption.
- **Preconditions:**
  1. The administrator is authenticated and authorized to view global reporting data.
  2. Data is available for the requested period and metrics.
- **Postconditions:**
  1. A report is displayed with its metrics, period, filters, and data coverage.
  2. Empty, incomplete, invalid, unauthorized, and failed results are reported explicitly.
- **Main Success Scenario:**
  1. The administrator opens the statistics and analytics area.
  2. The administrator selects an available report, time range, and supported filters or grouping options.
  3. The system validates the request and calculates the report from available data.
  4. The system presents results with metric names, time boundaries, and data-coverage limitations.
  5. The administrator optionally exports the report in a supported format.
- **Alternative / Exception Flows:**
  - **A1. Unauthorized administrator:** Access to global reports is denied.
  - **A2. No data for period:** The system indicates that rather than presenting misleading zero or partial results.
  - **A3. Invalid or broad request:** The system explains how the request can be narrowed.
  - **A4. Report generation failure:** The system reports the failure and does not show incomplete results as complete.

## RADIT Disciplines
- [x] Requirements
- [x] Analysis: [activity diagram](../diagrams/UC-ADM-05/uc-adm-05-activity.puml) (client/server swimlanes, main flow + A1–A4), [analysis class diagram](../diagrams/UC-ADM-05/uc-adm-05-class-analysis.puml) and communication diagrams of the [normal flow](../diagrams/UC-ADM-05/uc-adm-05-comm-normal.puml), [A1](../diagrams/UC-ADM-05/uc-adm-05-comm-alt-a1.puml), [A2](../diagrams/UC-ADM-05/uc-adm-05-comm-alt-a2.puml), [A3](../diagrams/UC-ADM-05/uc-adm-05-comm-alt-a3.puml) and [A4](../diagrams/UC-ADM-05/uc-adm-05-comm-alt-a4.puml). Each diagram has its rendered `.png` next to the `.puml`. `UsageReport` belongs to C10 and is calculated on each request (not stored); the audit trail of C1 is only read.
- [x] Design: contracts in `sescam-common` (`common.analytics`, see below), [design class diagram](../diagrams/UC-ADM-05/uc-adm-05-class-design.puml) and [design sequence diagram](../diagrams/UC-ADM-05/uc-adm-05-sequence-design.puml) of the server; [client design class diagram](../diagrams/UC-ADM-05/uc-adm-05-class-design-client.puml) and [client design sequence diagram](../diagrams/UC-ADM-05/uc-adm-05-sequence-design-client.puml).
- [x] Implementation: **server** – `sescam-analytics` 1.2.0 (see the version note): `UsageStatisticsServiceImpl`, `UsageStatisticsRules`, `UsageModuleClassifier`, `UsageReportCalculator`, `UsageReportExporter`; `sescam-server-app`: `AuditTrailUsageEventSource`, `UsageStatisticsRestController`, `UsageStatisticsExceptionHandler`, `UsageStatisticsWiringConfig`. **Client** – `UsageStatisticsViewController` (`/statistics/usage`, linked from the audit page), `UsageStatisticsForm`, `UsageStatisticsApiClient`, `StatisticsClientException`, `statistics/usage.html`.
- [x] Testing: **server** `UsageStatisticsRulesTest` (6), `UsageModuleClassifierTest` (35, real audit action names), `UsageReportCalculatorTest` (11), `UsageReportExporterTest` (6), `UsageStatisticsServiceImplTest` (24: main flow per grouping and report type, module filter, A1 incl. compliance reviewer and blank actor, A2 `EMPTY`, `INCOMPLETE` and all days unread, A3 per field with the hint, A4, mandatory audit failing, CSV/JSON export, export failure), `AuditTrailUsageEventSourceTest` (9: whole period, day by day, day still too broad, mapped errors, Madrid day boundaries and DST), `UsageStatisticsRestControllerTest` (11, MockMvc), `UsageStatisticsIntegrationTest` (4, real C1 audit wiring); **common** `UsageStatisticsContractsTest` (6). `sescam-analytics` 95 tests, line coverage 96.3%; `sescam-server-app` 151 tests, 90.1%; `sescam-common` 83.5%. **Client** `UsageStatisticsFormTest` (12), `UsageStatisticsApiClientTest` (13), `UsageStatisticsViewControllerTest` (17: A1 on every endpoint without server call, A2 without tables, `INCOMPLETE` warning, A3 client and server errors, A4 without partial figures, CSV/JSON download, export failure); `sescam-client-app` 380 tests, line coverage 94.3%.

## Contracts and Interfaces
- **System:** sescam-analytics.
- **Inputs:** Report or metric selection, time range, supported filters and grouping options, and authenticated administrator identity.
- **Outputs:** Global statistics and usage results, data-coverage or freshness information, and explicit validation, empty-result, authorization, and error messages.

**Design (in `sescam-common`, package `com.sescam.radiodiagnostics.common.analytics`):**
- `UsageStatisticsService`: `generateUsageReport(UsageReportRequestDTO)` (steps 2–4, A1–A4) and `exportUsageReport(UsageReportRequestDTO, ReportExportFormat)` (step 5, CSV or JSON).
- Port `UsageEventSource` (read-only, ADR-014): the audited events of a period. The server wires `AuditTrailUsageEventSource` over `AuditQueryService` (UC-ADM-03) with the requester's identity, so C1 applies and audits its own access rules. It reads the whole period and, if C1 answers "too broad" (more than 500 events), day by day; a day that is still too broad is reported in `unreadDays`.
- DTOs: `UsageReportRequestDTO` (period of at most 31 days, `MAX_PERIOD_DAYS`, the same limit as the audit search), `UsageReportDTO`, `UsageBreakdownRowDTO`, `UsageEventBatchDTO`, `UsageEventDTO` (timestamp, actor and action only).
- Enums: `UsageReportType` (`SYSTEM_ACTIVITY`, `ACCESS_DENIALS`, `FAILED_OPERATIONS`), `UsageGrouping` (`DAY`, `MODULE`, `ACTION`), `UsageModule` (C1–C10 and `OTHER`, derived from the audited action).
- Reused from UC-AAD-06 (C10 1.0.0): `OperationalMetricDTO`, `ReportDataQualityStatus` (`COMPLETE`, `EMPTY` for A2, `INCOMPLETE` when days could not be read), `ReportExportFormat`, `ExportedReportDTO` and the error family `UnauthorizedReportAccessException` (403 `ACCESS_DENIED`, A1), `InvalidReportFilterException` (400 `INVALID_STATISTICS_REQUEST` with the fields and a hint to narrow the request, A3), `ReportingSourceUnavailableException` (503 `SERVICE_UNAVAILABLE`, A4) and `ReportExportException` (500 `REPORT_EXPORT_FAILED`).
- Access: `AccessControlService.canViewUsageStatistics`, decided by C1 with the user's stored roles (ADR-021): only `SYSTEM_ADMINISTRATOR` and `ADMINISTRATOR`, whole name, trimmed, ignoring case. [DEPRECATED: the `ADMIN` alias and the audit access policy were removed by ADR-021.]
- Audit (NFR-11): `USAGE_STATISTICS_ACCESS_DENIED`, `_REJECTED`, `_FAILED` and `_EXPORT_FAILED` best effort; `USAGE_STATISTICS_GENERATED` and `_EXPORTED` mandatory (if they fail, nothing is returned).
- REST (server slice): `GET /api/v1/usage-statistics` and `GET /api/v1/usage-statistics/export` (`reportType`, `fromDate`, `toDate`, `grouping`, `module`, `format`; actor from `X-Actor-Id` / `X-Actor-Role`).
- Data protection: the report has counts only (actions, distinct users, denials, failures); no patient ids, resource keys, values or details of the audit records leave C10, neither on screen nor in the export.

## Acceptance Criteria
- [x] Authorized administrators can generate global statistics and usage reports for a selected period.
- [x] Reports identify metrics, period, and filters used.
- [x] Empty or incomplete data coverage is communicated and not misrepresented. *`EMPTY` shows a message and no figures; `INCOMPLETE` lists the days that could not be read.*
- [x] Invalid requests and report-generation failures are clearly reported. *A3 names the fields and how to narrow the request; A4 shows no partial figures.*
- [x] Unauthorized users cannot access global reporting data. *Refused by the client before any call and by the server before reading the audit trail (`canViewUsageStatistics`, needs the C1 owner's approval).*
- [x] Export follows access-control and data-protection requirements. *Same role check, mandatory `USAGE_STATISTICS_EXPORTED` audit; the file has counts only.*

## Decisions (DECISIONS.md)
- See [DECISIONS.md](../../DECISIONS.md).
- **Ratified at the team meeting of 09/12 as [ADR-020](../../DECISIONS18-11.md#adr-020-usage-statistics-are-computed-from-the-c1-audit-trail):**
  - *Usage data = the audit trail of C1.* Every module already records who did what and when (NFR-11), so no new usage counters are added to the modules.
  - *Available reports:* system activity, access denials and failed operations, grouped by day, module or action, with an optional module filter (FR-ADM-22..26).
  - *Limits:* at most 31 days per report (the audit search limit of UC-ADM-03); a day with more than 500 events is reported as not read (`INCOMPLETE`) instead of failing the report. Each audit search is itself audited by C1 (`AUDIT_RECORDS_QUERIED`), so the day-by-day fallback adds up to 31 such entries, which appear as SECURITY activity. If more volume is needed, C1 could offer an aggregate count method (C1 owner's decision).
  - *Exporter:* ADM-05 has its own CSV/JSON exporter because `ReportExporterGateway` of UC-AAD-06 takes an `OperationalReportDTO`; the two could share a generic exporter later (C10 owner and UC-AAD-06 author).
- **Dependency:** `sescam-analytics` 1.0.0 is created by UC-AAD-06 (#229); ADM-05 was planned as 1.1.0. **Version note:** UC-PHY-06 (#241, #242) reached `develop` first with 1.2.0, so ADM-05 is delivered in `sescam-analytics` **1.2.0** together with PHY-06 instead of a separate 1.1.0 release (merge order; no 1.3.0 before the feature freeze). Both slices of ADM-05 reached `develop` through #234 (#235 was merged into the server branch).

## Effort Estimation
- **Estimated effort without AI:** 10 hours
- **Estimated effort with AI (Copilot):** 5 hours
- **Estimated effort with AI + 25% safety margin:** 6.25 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
