# UC-PHY-02 – Order Periodic Follow-up Surveillance Procedure (C4 v1.1.0)

## Use Case
- **UC:** `UC-PHY-02`
- **RF:** `FR-PHY-04`, `FR-PHY-05`
- **Phase:** Construction
- **Iteration:** 3
- **Module:** `sescam-orders` (C4, v1.1.0)
- **Priority:** Medium (ISO/IEC/IEEE 29148:2018)
- **UML Relationships:**
  - `<<include>>` Verify Patient Safety Constraints & Contrast Allergies
  - `<<extend>>` UC-PHY-04 (Diagnostic Reporting) [Extension Point: FollowUpRecommendation]
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#20](https://github.com/paticama/ISO26-ISO2-A1.01/issues/20)
- **Actor:** Physician
- **Secondary Actors:** none. The follow-ups are handed to `sescam-admissions` (C5, waitlist of UC-AAD-03) as events (PLAN18-11 §10 drops "Administrative / Admissions System" as an actor).
- **Description:** Enables a physician to prescribe recurring follow-up diagnostic procedures with defined recurrence intervals, automatically generating future scheduling requirements.
- **Preconditions:**
  1. The physician is authenticated via SSO and has selected an active patient.
  2. The selected procedure type in the catalogue is marked as eligible for periodic follow-up surveillance.
- **Postconditions:**
  1. A periodic surveillance plan is registered in the system.
  2. Future scheduling requirements are automatically computed and queued in the administrative waitlist according to defined recurrence intervals.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** The physician selects the option to prescribe a periodic follow-up surveillance procedure (or triggers it as an extension from diagnostic report conclusion in `UC-PHY-04`).
  2. **[Server]** The system queries the catalogue and returns only examination types flagged as eligible for periodic surveillance.
  3. **[Client]** The physician selects the examination type and specifies the clinical surveillance protocol (e.g., pulmonary nodule surveillance, oncological restaging, periodic screening).
  4. **[Client]** The physician enters clinical indication, justification, priority level, and selects the recurrence interval (3, 6, or 12 months).
  5. **[Server]** **`<<include>>` Verify Patient Safety Constraints & Contrast Allergies:** The server validates patient safety rules and contrast suitability for the recurring protocol.
  6. **[Client -> Server]** The physician submits the surveillance plan (`PeriodicOrderDTO`).
  7. **[Server]** The system stores the surveillance master plan, calculates future trigger dates, and queues automated scheduling tickets for Admissions.
  8. **[Client]** Displays confirmation of the periodic surveillance schedule roadmap.
- **Alternative / Exception Flows:**
  - **3a. Ineligible procedure selected [Client]:** If an examination type not eligible for periodic surveillance is selected, the client disables recurrence options and redirects to standard single order entry (`UC-PHY-01`).

## RADIT Disciplines
- [x] Requirements: Specify surveillance recurrence intervals (3, 6, 12 months) and eligibility filtering.
- [x] Analysis: [analysis class diagram](../diagrams/UC-PHY-02/uc-phy-02-class-analysis.puml) (`SurveillancePlan` and its `FollowUpOccurrence`s in C4; the waitlist stays in C5 and the report in C7, referenced by id) and communication diagrams ([normal](../diagrams/UC-PHY-02/uc-phy-02-comm-normal.puml), [3a, safety and invalid data](../diagrams/UC-PHY-02/uc-phy-02-comm-alt.puml)).
- [x] Design: interfaces and DTOs in `sescam-common` (see Contracts below); server [design class diagram](../diagrams/UC-PHY-02/uc-phy-02-class-design.puml) and [sequence diagram](../diagrams/UC-PHY-02/uc-phy-02-sequence-design.puml). Client [design class diagram](../diagrams/UC-PHY-02/uc-phy-02-client-class-design.puml) and [sequence diagram](../diagrams/UC-PHY-02/uc-phy-02-client-sequence-design.puml).
- [x] Implementation: server slice (`sescam-orders` 1.1.0 + `SurveillanceRestController`) and client slice (`SurveillanceViewController`, `SurveillanceApiClient`, `SurveillancePlanForm`, views `orders/surveillance-new` and `orders/surveillance-detail` in `sescam-client-app`).
- [x] Testing: JUnit 5 + Mockito, one test per acceptance criterion and per alternative flow, JaCoCo ≥ 80% (`SurveillanceServiceImplTest`, `RecurrenceCalculatorTest`, `SurveillanceRestControllerTest`, `SurveillanceViewControllerTest`, `SurveillanceApiClientTest`, `SurveillancePlanFormTest`).

## Contracts and Interfaces
- `Surveillance interface:` `com.sescam.radiodiagnostics.common.orders.SurveillanceService` (C4): `listEligibleExamTypes`, `createSurveillancePlan(PeriodicOrderDTO)`, `getSurveillancePlan`, `listUpcomingFollowUps(daysAhead)` (reminder when the surveillance window approaches, for the physician and later for C8 notifications).
- DTOs and enums in `common.orders`: `PeriodicOrderDTO`, `SurveillancePlanDTO`, `FollowUpOccurrenceDTO`, `UpcomingFollowUpDTO`, `RecurrenceInterval` (3, 6 or 12 months), `FollowUpStatus`.
- Recurrence rule: the physician chooses how many follow-ups (at least 1) and the plan may cover at most 24 months (`RecurrenceInterval.MAX_HORIZON_MONTHS`): up to 8 every 3 months, 4 every 6 months or 2 every 12 months. Due dates are `start + n x interval`, counted from the prescription date, so month ends do not drift.
- Catalogue (C2): `ExamTypeService.isEligibleForSurveillance(code)` and `listSurveillanceEligibleExamTypes()`, added as `default` methods (no change for current implementations; needs the C2 owner's approval, ADR-013). Until C2 implements them, the C4 stand-in flags chest X-ray, abdominal CT, brain MRI and abdominal ultrasound as eligible.
- Admissions hand-off (ADR-014): one `FollowUpQueuedEvent` per follow-up through the outbound port `SurveillanceEventPublisher`, wired in `sescam-server-app` to `FollowUpSchedulingQueue` / `OrderRepositoryPendingOrderGateway` so Admissions (UC-AAD-03 waitlist and UC-AAD-05 booking) receives queued follow-ups.
- Extension from UC-PHY-04: `PeriodicOrderDTO.sourceReportId` (report that recommended the follow-up) and `baselineOrderId` (baseline study) link the plan to its clinical origin.
- Collaborators: `AccessControlService.canOrderProcedures` and `AuditService` (C1, NFR-11; audit before saving, compensating entry if the save fails), `PatientSafetyGateway` (C9) and `SafetyRules` with the same override rule as UC-PHY-01 (every incompatible constraint acknowledged + justification).
- Client: `GET /orders/surveillance/new` (optional `patientId`, `examTypeCode`, `sourceReportId` so UC-PHY-04 can link to it), `POST /orders/surveillance`, `GET /orders/surveillance/{planId}`. 3a: an ineligible type disables recurrence and links to `/orders/new` (UC-PHY-01).
- `Errors:` 400 `INVALID_DATA` (missing data, recurrence out of range), 403 `FORBIDDEN`, 404 `EXAM_TYPE_NOT_FOUND` / `PLAN_NOT_FOUND`, 422 `INELIGIBLE_EXAM_TYPE` (3a) / `SAFETY_ALERT`.
- REST API (server-app): `GET /api/v1/orders/surveillance-plans/eligible-exam-types`, `POST /api/v1/orders/surveillance-plans` (201), `GET /api/v1/orders/surveillance-plans/{planId}`, `GET /api/v1/orders/surveillance-plans/upcoming?days=30`.
- Analysis and design diagrams: [`docs/diagrams/UC-PHY-02/`](../diagrams/UC-PHY-02/)

## Acceptance Criteria
- [x] Ineligible examination types cannot be configured for recurrence.
- [x] Future scheduling requirements accurately computed and queued.

## Decisions (DECISIONS.md)
- Complies with **ADR-001** and **ADR-003**.

## Effort Estimation
- **Estimated effort without AI:** 6 hours
- **Estimated effort with AI (Copilot):** 2.5 hours
- **Estimated effort with AI + 25% safety margin:** 3.13 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
