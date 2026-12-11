# UC-PAT-05 – Submit Incident Report (C8 v1.1.0)

## Use Case
- **UC:** `UC-PAT-05`
- **RF:** `FR-PAT-14`
- **Phase:** Construction
- **Iteration:** 3
- **Module:** `sescam-communication` (C8, v1.1.0; 1.0.0 came with UC-PAT-03)
- **Priority:** Medium (ISO/IEC/IEEE 29148:2018 / Inherited from FR-PAT-14)
- **UML Relationships:**
  - Related Use Cases: UC-PHY-05 records clinical incidents during the examination (C7, own types and severity); a patient incident may link that procedure, but they do not share categories (ADR-019); UC-PAT-01 and UC-PAT-02 provide the appointments and procedures an incident can refer to.
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#103](https://github.com/paticama/ISO26-ISO2-A1.01/issues/103)
- **Actor:** Patient
- **Secondary Actors:** Admissions Staff (reviews submitted incidents — operational assumption)
- **Description:** Enables a patient to report an incident related to the radiology service (scheduling, waiting time, facilities, care received, or a clinical concern), optionally linked to one of their appointments or procedures, and to follow its status.
- **Preconditions:**
  1. The patient is authenticated via corporate Single Sign-On (SSO).
- **Postconditions:**
  1. The incident is stored with status `Received`, a tracking identifier, and the authenticated patient as author.
  2. The incident is available to the reviewing staff.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** The patient opens the *Report an Incident* section of the patient portal.
  2. **[Server]** The system returns the incident categories and the patient's recent appointments and procedures.
  3. **[Client]** The patient selects a category, optionally links an appointment or procedure, and enters the date and a description.
  4. **[Client]** The client checks the mandatory fields and submits the report.
  5. **[Server]** The server validates the data and ownership of the linked item, stores the incident with status `Received`, assigns a tracking identifier, and records an audit entry.
  6. **[Client]** The system displays the confirmation with the tracking identifier.
- **Alternative / Exception Flows:**
  - **A1. Missing mandatory data [Client]:** Submission is blocked and the missing fields are highlighted.
  - **A2. Clinical concern category selected [Client]:** The system reminds the patient that the portal is not an emergency channel and shows the service and emergency contact numbers before allowing submission.
  - **A3. Linked item not owned by the patient [Server -> Client]:** The submission is rejected and the attempt is audited.
  - **A4. Consult previous incidents [Client -> Server]:** The patient opens *My Incidents* and the system lists their incidents with status (`Received`, `In Review`, `Closed`) and staff response.

## RADIT Disciplines
- [x] Requirements: Specify incident submission, categories, linking, and status tracking.
- [x] Analysis: [activity diagram](../diagrams/UC-PAT-05/uc-pat-05-activity.puml) (client/server swimlanes, main flow + A1–A4) and [analysis class diagram](../diagrams/UC-PAT-05/uc-pat-05-class-analysis.puml); communication diagrams of the [normal flow](../diagrams/UC-PAT-05/uc-pat-05-comm-normal.puml), [A1](../diagrams/UC-PAT-05/uc-pat-05-comm-alt-a1.puml), [A2](../diagrams/UC-PAT-05/uc-pat-05-comm-alt-a2.puml), [A3](../diagrams/UC-PAT-05/uc-pat-05-comm-alt-a3.puml) and [A4](../diagrams/UC-PAT-05/uc-pat-05-comm-alt-a4.puml). Each diagram has its rendered `.png` next to the `.puml`. `PatientIncident` belongs to C8; appointments (C5) and procedures (C7) are only read. Relation with `ClinicalIncident` (C7): see the proposal under Decisions.
- [x] Design: contracts in `sescam-common` (`common.communication`, see below), [design class diagram](../diagrams/UC-PAT-05/uc-pat-05-class-design.puml) and [design sequence diagram](../diagrams/UC-PAT-05/uc-pat-05-sequence-design.puml) of the server; [client design class diagram](../diagrams/UC-PAT-05/uc-pat-05-class-design-client.puml) and [client design sequence diagram](../diagrams/UC-PAT-05/uc-pat-05-sequence-design-client.puml).
- [x] Implementation: **server** – `sescam-communication` 1.1.0: `PatientIncident`, `PatientIncidentRepository` (in-memory, atomic save), `IncidentRules`, `PatientIncidentServiceImpl`; stand-in `NoOpPatientIncidentEventPublisher` (best effort: a failing publish is audited as `PATIENT_INCIDENT_EVENT_FAILED` and the stored incident is still confirmed); `sescam-server-app`: `PatientCareItemGatewayAdapter` (real C5 `PatientAppointmentService` and C7 `PatientHistoryService`), `PatientIncidentRestController`, `PatientIncidentExceptionHandler`, `PatientIncidentWiringConfig`. **Client** – `PatientIncidentViewController`, `PatientIncidentForm`, `PatientIncidentApiClient`, `IncidentClientException`, `incidents/new.html`, `incidents/mine.html`.
- [x] Testing: **server** `IncidentRulesTest` (11), `PatientIncidentServiceImplTest` (23: main flow, A1, A2, A3 with another patient's and an unknown item, A4, non-patient and blank actor, audit failures and the compensating entry, failing event publisher, tracking number clashes), `PatientIncidentSupportTest` (6), `PatientCareItemGatewayAdapterTest` (10: C5 and C7 items, one module failing, A3 lookups), `PatientIncidentRestControllerTest` (7, MockMvc, real C7 wiring); `sescam-communication` 58 tests, line coverage 94.2%; `sescam-server-app` 78 tests, 90.9%. **Client** `PatientIncidentFormTest` (13), `PatientIncidentApiClientTest` (12), `PatientIncidentViewControllerTest` (15), `PatientIncidentNoServicePhoneTest` (1): A1, A2 (with and without a service phone), A3 message, A4 list, Post/Redirect/Get, non-patient refusal, "could not confirm" after a timeout or 5xx; `sescam-client-app` line coverage 93.5%. **Common** `PatientIncidentContractsTest` (5).

## Contracts and Interfaces
- `Client:` Patient portal (web and mobile) for incident form and incident list.
- `Server:` Incident service in `sescam-communication`, REST endpoint in `sescam-server-app`.
- `Incident registry interface:` `PatientIncidentRepository` in C8, separate from the clinical incidents of UC-PHY-05 (C7), see ADR-019.
- `Audit interface:` Records author, timestamp, and outcome.
- `Errors:` `INVALID_INCIDENT_DATA` and `ACCESS_DENIED` are returned explicitly; no error is treated as success.

**Design (in `sescam-common`, package `com.sescam.radiodiagnostics.common.communication`):**
- `PatientIncidentService`: `getIncidentFormData(actorId, actorRole)` (step 2), `submitIncident(SubmitIncidentDTO)` (steps 4–5, A2, A3), `listMyIncidents(actorId, actorRole)` (A4).
- Ports: `PatientCareItemGateway` (the patient's appointments from C5 and procedures from C7; adapter `PatientCareItemGatewayAdapter` in `sescam-server-app` over `PatientAppointmentService` and `PatientHistoryService`; an appointment is a `bookingId`, a procedure an `executionId`) and `PatientIncidentEventPublisher` (incident reported → reviewing staff, ADR-014; no-op until a subscriber exists).
- DTOs: `SubmitIncidentDTO` (description at most 2000 characters, `emergencyNoticeAcknowledged` for A2), `PatientIncidentDTO`, `IncidentFormDataDTO`, `LinkableItemDTO`, `PatientIncidentReportedEvent`.
- Enums: `PatientIncidentCategory` (`SCHEDULING`, `WAITING_TIME`, `FACILITIES`, `CARE_RECEIVED`, `CLINICAL_CONCERN`), `PatientIncidentStatus` (`RECEIVED`, `IN_REVIEW`, `CLOSED`), `LinkedItemType` (`APPOINTMENT`, `PROCEDURE`).
- Exceptions: `InvalidIncidentDataException` (400 `INVALID_INCIDENT_DATA`, with the invalid fields), `UnauthorizedIncidentAccessException` (403 `ACCESS_DENIED`), `LinkedItemNotOwnedException` (403 `ACCESS_DENIED`, A3; a missing item and another patient's item get the same answer).
- Access: default method `AccessControlService.canReportOwnIncidents` (only `PATIENT`; role name trimmed and compared ignoring case, the same rule as UC-PAT-01). **Needs the C1 owner's approval** and stays a temporary rule until #184.
- The patient is the authenticated actor (`actorId` = patient id, as in UC-PAT-01).
- REST (server slice): `GET /api/v1/patient-incidents/form-data`, `POST /api/v1/patient-incidents`, `GET /api/v1/patient-incidents/mine`.

## Acceptance Criteria
- [x] The patient can submit an incident with category, date, and description.
- [x] The incident can be linked only to the patient's own appointments or procedures. *A missing item and another patient's item get the same 403, so a patient cannot probe other items. The items come from C5 (`listMyAppointments`, appointments from today on) and C7 (`listMyHistory`, completed procedures, identified by `executionId`); past appointments are not linkable until C5 lists them.*
- [x] Selecting a clinical concern shows the emergency warning before submission. *The client does not send the report until the patient acknowledges the notice (emergency number and service phone); the server repeats the check (`emergencyNoticeAcknowledged`). The radiology service phone (`sescam.client.service-phone`) is empty until the real number is known, and the notice then shows only the emergency number 112.*
- [x] The patient receives a tracking identifier and can follow the incident status. *Tracking number `INC-<year>-<8 hex>`, unique (checked before saving, the repository also refuses duplicates); status changes by staff (`IN_REVIEW`, `CLOSED`) need the staff review use case, which is not in the plan.*
- [x] Every submitted incident is attributed to the authenticated patient and audited. *Audited before saving (`PATIENT_INCIDENT_SUBMITTED`), with `PATIENT_INCIDENT_SUBMISSION_FAILED` if the save fails; refusals, the form and the list are audited too.*

## Decisions (DECISIONS.md)
- See [DECISIONS.md](../../DECISIONS.md).
- Operational assumption (pending ratification): patient incidents are reviewed by Admissions Staff, who forward clinical concerns to the responsible physician.
- **Two entities (ADR-019, approved on 09/12, closes open decision #1 of PLAN18-11 §9).** `ClinicalIncident` (C7, UC-PHY-05) is logged by staff during an examination, with clinical types and severity. `PatientIncident` (C8, this use case) is a complaint or concern from the patient, with its own categories and review status. A patient incident may link the procedure (`LinkedItemType.PROCEDURE`, `executionId`, the same id `ClinicalIncident` uses), so staff can relate both, but they do not share an entity or a category list. This matches the module table of PLAN18-11 §3 (C7 owns `ClinicalIncident`, C8 owns `PatientIncident`).
- **Dependency:** `sescam-communication` 1.0.0 was created by UC-PAT-03 (#212, #213); PAT-05 adds its own classes next to the notification ones and takes the module to 1.1.0.

## Effort Estimation
- **Estimated effort without AI:** 5 hours
- **Estimated effort with AI (Copilot):** 3 hours
- **Estimated effort with AI + 25% safety margin:** 3.75 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
