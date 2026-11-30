# UC-PAT-02 – Consult My Diagnostic History and Reports (C7 v1.2.0)

## Use Case
- **UC:** `UC-PAT-02`
- **RF:** `FR-PAT-11`, `FR-PAT-12`, `FR-PAT-13`
- **Phase:** Construction
- **Iteration:** 3
- **Module:** `sescam-diagnostics` (C7, v1.2.0)
- **Priority:** Medium by team decision; FR-PAT-11 to FR-PAT-13 were aligned to Medium so the use case matches the rule that a use case takes the highest priority among its functional requirements.
- **UML Relationships:**
  - Related Use Cases: UC-PHY-05 registers the executed procedures listed here; UC-PHY-04 produces the signed reports and addenda; UC-PAT-03 sends the report-availability notice that links to this use case.
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#106](https://github.com/paticama/ISO26-ISO2-A1.01/issues/106)
- **Actor:** Patient
- **Secondary Actors:** Hospital EHR (HCE) (read-only source of synchronized reports)
- **Description:** Enables a patient to consult the history of their completed diagnostic procedures, check whether the report of each procedure is pending or available, and read the finalized report.
- **Preconditions:**
  1. The patient is authenticated via corporate Single Sign-On (SSO).
  2. The patient is registered in the system (UC-AAD-01).
- **Postconditions:**
  1. The patient has consulted only their own procedures and reports.
  2. Each consultation of clinical data is recorded in the audit log.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** The patient opens the *My Diagnostic History* section of the patient portal.
  2. **[Server]** The system retrieves the completed procedures that belong to the authenticated patient, with execution date, examination type, modality, centre, and report status (`Pending` or `Available`).
  3. **[Client]** The system displays the history in reverse chronological order, with filters by date range and modality.
  4. **[Client]** The patient selects a procedure.
  5. **[Server]** The system returns the procedure details (execution date, examination type, ordering physician, report status) and, if the report is available, the finalized report with its signature date and any addenda. The consultation is audited.
  6. **[Client]** The system displays the details and the report.
- **Alternative / Exception Flows:**
  - **A1. No completed procedures [Server -> Client]:** The system informs the patient that there are no records yet.
  - **A2. Report pending [Server -> Client]:** The procedure is shown with status `Pending`; no draft content is ever displayed.
  - **A3. Report with addenda [Server -> Client]:** The latest signed version is shown, marked as amended, together with the list of addenda and their dates.
  - **A4. EHR unavailable [Server -> Client]:** The system shows the data stored locally and warns that external records may be incomplete.
  - **A5. Procedure not owned by the patient [Server -> Client]:** Access is denied and the attempt is audited.

## RADIT Disciplines
- [x] Requirements: Specify history consultation, report-status checking, and finalized-report display.
- [x] Analysis: Define read access from the patient views to `sescam-diagnostics` and the EHR adapter ([`uc-pat-02-class-analysis.puml`](../diagrams/UC-PAT-02/uc-pat-02-class-analysis.puml); communication diagrams: [normal](../diagrams/UC-PAT-02/uc-pat-02-comm-normal.puml), [A1](../diagrams/UC-PAT-02/uc-pat-02-comm-alt-a1.puml), [A2](../diagrams/UC-PAT-02/uc-pat-02-comm-alt-a2.puml), [A3](../diagrams/UC-PAT-02/uc-pat-02-comm-alt-a3.puml), [A4](../diagrams/UC-PAT-02/uc-pat-02-comm-alt-a4.puml), [A5](../diagrams/UC-PAT-02/uc-pat-02-comm-alt-a5.puml)).
- [x] Design: Define history and report DTOs and read-only query interfaces (`PatientHistoryService` in `sescam-common`; [`uc-pat-02-class-design.puml`](../diagrams/UC-PAT-02/uc-pat-02-class-design.puml), [`uc-pat-02-sequence-design.puml`](../diagrams/UC-PAT-02/uc-pat-02-sequence-design.puml), [`uc-pat-02-client-class-design.puml`](../diagrams/UC-PAT-02/uc-pat-02-client-class-design.puml), [`uc-pat-02-client-sequence-design.puml`](../diagrams/UC-PAT-02/uc-pat-02-client-sequence-design.puml)).
- [x] Implementation: Server slice (`sescam-diagnostics` `1.2.0`: `PatientHistoryServiceImpl`, `NoOpEhrDiagnosticHistoryGateway`; `PatientHistoryRestController`, `PatientHistoryExceptionHandler` in `sescam-server-app`) and client slice (`PatientHistoryViewController`, `PatientHistoryApiClient`, `patient-history/index.html`, `patient-history/detail.html` in `sescam-client-app`).
- [x] Testing: Tests for ownership (A5), draft-report concealment (A2), addenda display (A3), EHR fallback (A4), and audit of consultations (`PatientHistoryContractsTest`, `PatientHistoryServiceImplTest`, `PatientHistoryRestControllerTest`, `PatientHistoryApiClientTest`, `PatientHistoryViewControllerTest`).

## Contracts and Interfaces
- `Client:` Patient portal (`/patient/diagnostics`, `/patient/diagnostics/{executionId}`) in `sescam-client-app` for history list, filters, and report view.
- `Server:` `PatientHistoryService` in `sescam-diagnostics` (`v1.2.0`), REST endpoint `/api/v1/patient/diagnostics` in `sescam-server-app`.
- `Reporting interface:` Read-only access to finalized/amended reports and addenda produced in UC-PHY-04 (`ReportRepository`).
- `EHR interface:` `EhrDiagnosticHistoryGateway` (stand-in `NoOpEhrDiagnosticHistoryGateway` until C9 integration).
- `Audit interface:` `AuditService` records every consultation and access denial (`NFR-11`).
- `Errors:` `RECORD_NOT_FOUND` (404), `ACCESS_DENIED` (403), `REPORT_NOT_AVAILABLE` (409), and `EHR_UNAVAILABLE` (503 / local fallback warning) are returned explicitly; no error is treated as success.

## Acceptance Criteria
- [x] The patient sees only their own completed procedures; any attempt to access another patient's record is denied and audited.
- [x] Each procedure shows its report status as `Pending` or `Available`.
- [x] Draft reports are never visible to the patient.
- [x] Finalized reports show their signature date and any addenda.
- [x] Every consultation of a report is recorded in the audit log.

## Decisions (DECISIONS.md)
- See [DECISIONS.md](../../DECISIONS.md).
- Operational assumption: only reports signed in UC-PHY-04 are released to the patient.

## Effort Estimation
- **Estimated effort without AI:** 8 hours
- **Estimated effort with AI (Copilot):** 4.5 hours
- **Estimated effort with AI + 25% safety margin:** 5.63 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
