# UC-PAT-06 – Complete Satisfaction Survey (C8 v1.2.0)

## Use Case
- **UC:** `UC-PAT-06`
- **RF:** `FR-PAT-15`
- **Phase:** Late Construction
- **Iteration:** 4
- **Module:** `sescam-communication` (C8, v1.2.0)
- **Priority:** Low (ISO/IEC/IEEE 29148:2018 / Inherited from FR-PAT-15)
- **UML Relationships:**
  - Related Use Cases: UC-PHY-05 marks the procedure as executed, which makes the survey available; UC-AAD-06 and UC-ADM-05 consume the aggregated results.
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#159](https://github.com/paticama/ISO26-ISO2-A1.01/issues/159), sub-issue of [#104](https://github.com/paticama/ISO26-ISO2-A1.01/issues/104)
- **Actor:** Patient
- **Secondary Actors:** None
- **Description:** Enables a patient to answer a satisfaction survey about a procedure they attended, so that the service can evaluate and improve the quality of care.
- **Preconditions:**
  1. The patient is authenticated via corporate Single Sign-On (SSO).
  2. The patient has at least one executed procedure whose survey has not been answered and is within the configured answer window.
- **Postconditions:**
  1. The answers are stored linked to the procedure, and the survey is marked as `Answered`.
  2. The answers are available to the statistics use cases only in aggregated form.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** The patient opens the *Surveys* section of the patient portal.
  2. **[Server]** The system lists the executed procedures of the patient with a pending survey.
  3. **[Client]** The patient selects a procedure.
  4. **[Server]** The system returns the configured questionnaire (rating questions and an optional comment).
  5. **[Client]** The patient answers the questions; the client checks the required answers and submits the survey.
  6. **[Server]** The server validates the answers, stores them linked to the procedure, and marks the survey as `Answered`.
  7. **[Client]** The system displays a thank-you confirmation.
- **Alternative / Exception Flows:**
  - **A1. No pending surveys [Server -> Client]:** The system informs the patient that there are no surveys to answer.
  - **A2. Required answers missing [Client]:** Submission is blocked and the unanswered questions are highlighted.
  - **A3. Survey already answered [Server -> Client]:** The second submission is rejected and the patient is informed.
  - **A4. Answer window expired [Server -> Client]:** The survey is no longer available and the patient is informed.

## RADIT Disciplines
- [x] Requirements: Specify survey availability, questionnaire, validation, and single submission.
- [x] Analysis: [activity diagram (PNG)](../diagrams/UC-PAT-06/uc-pat-06-activity.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-activity.puml)); [analysis class diagram (PNG)](../diagrams/UC-PAT-06/uc-pat-06-class-analysis.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-class-analysis.puml)) defines C8 response ownership and C7/C1/analytics boundaries; communication diagrams for the [normal flow (PNG)](../diagrams/UC-PAT-06/uc-pat-06-comm-normal.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-comm-normal.puml)), [A1 no pending surveys (PNG)](../diagrams/UC-PAT-06/uc-pat-06-comm-alt-a1.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-comm-alt-a1.puml)), [A2 required answers missing (PNG)](../diagrams/UC-PAT-06/uc-pat-06-comm-alt-a2.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-comm-alt-a2.puml)), [A3 already answered (PNG)](../diagrams/UC-PAT-06/uc-pat-06-comm-alt-a3.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-comm-alt-a3.puml)), and [A4 answer window expired (PNG)](../diagrams/UC-PAT-06/uc-pat-06-comm-alt-a4.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-comm-alt-a4.puml)).
- [x] Design: [server design class diagram (PNG)](../diagrams/UC-PAT-06/uc-pat-06-class-design.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-class-design.puml)) and [server sequence diagram (PNG)](../diagrams/UC-PAT-06/uc-pat-06-sequence-design.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-sequence-design.puml)) document DTOs, service ports, REST paths, and alternatives; [client design class diagram (PNG)](../diagrams/UC-PAT-06/uc-pat-06-class-design-client.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-class-design-client.puml)) and [client sequence diagram (PNG)](../diagrams/UC-PAT-06/uc-pat-06-sequence-design-client.png) ([PlantUML](../diagrams/UC-PAT-06/uc-pat-06-sequence-design-client.puml)) detail the patient portal views, validation, API client, and error handling.
- [x] Implementation: **server slice (issue #159)** – `sescam-communication` 1.2.0: `Survey`, atomic `SurveyRepository`, `SurveyRules`, `SurveyServiceImpl`; `sescam-server-app`: C7 `PatientHistoryService` adapter, REST controller, exception mapping, and UC-ADM-01 configuration wiring. **Client slice (issue #160)** – patient portal survey list and questionnaire, validation against configured required answers and rating bounds, REST integration using `sescam-common` DTOs, and confirmation/error handling.
- [x] Testing: `SurveyRulesTest`, `SurveyRepositoryTest`, `SurveyServiceImplTest` (availability, authorization, required answers, duplicate prevention, audit behavior, and aggregate identifiers); `PatientSurveyRestControllerTest` (HTTP routes and error mappings).

## Contracts and Interfaces
- `Client:` Patient portal (web and mobile) for survey list and questionnaire.
- `Server:` Survey service in `sescam-communication`, REST endpoint in `sescam-server-app`.
- `Procedure interface:` `ExecutedProcedureSurveyGateway` is adapted to C7 `PatientHistoryService.listMyHistory`; a procedure is identified by its `executionId`.
- `Analytics interface:` `SurveyAggregateDTO` exposes response/comment counts and per-question counts/averages, never patient, procedure, or response identifiers; access is restricted to operational-report or usage-statistics roles.
- `REST:` `GET /api/v1/patient-surveys` (pending list), `GET /api/v1/patient-surveys/{procedureId}/questionnaire`, `POST /api/v1/patient-surveys` (201 on success), and `GET /api/v1/patient-surveys/aggregates`.
- `Errors:` HTTP 400 `INVALID_SURVEY_ANSWERS` (invalid fields), 403 `ACCESS_DENIED`, 404 `SURVEY_NOT_AVAILABLE`, and 409 `SURVEY_ALREADY_SUBMITTED`; each error is explicit and is never treated as success.
- `Configuration:` `survey.questions` uses `id|prompt|required|minRating|maxRating` records separated by `;`; `survey.answer.window.days` is a positive day count. Both parameters are read at application startup, so changes require a server restart. Invalid questionnaire configuration is logged and falls back to the default questionnaire.

## Acceptance Criteria
- [x] Surveys are available only for the patient's own executed procedures and within the answer window.
- [x] Required answers and configured rating bounds are enforced before submission.
- [x] Each survey can be submitted only once, including concurrent submissions.
- [x] Statistics use cases receive only aggregate DTOs, without patient, procedure, or response identifiers.

## Decisions (DECISIONS.md)
- See [DECISIONS.md](../../DECISIONS.md).
- Operational assumption: the questionnaire and the answer window are configurable parameters (UC-ADM-01).
- Privacy limitation: averages are currently returned for any response count, including a single response. Although identifiers are omitted, small cohorts may still permit inference; consumers should treat low-count aggregates cautiously until a minimum cohort policy is agreed.

## Effort Estimation
- **Estimated effort without AI:** 6 hours
- **Estimated effort with AI (Copilot):** 3.5 hours
- **Estimated effort with AI + 25% safety margin:** 4.38 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
