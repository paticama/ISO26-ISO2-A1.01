# UC-AAD-03 – Manage Waitlist and Priority (C5 v1.4.0)

## Use Case
- **UC:** `UC-AAD-03`
- **RF:** `FR-AAD-10`, `FR-AAD-11`
- **Phase:** Construction
- **Iteration:** 3
- **Priority:** Medium
- **Module:** `sescam-admissions` (C5, v1.4.0)
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#86](https://github.com/paticama/ISO26-ISO2-A1.01/issues/86)
- **Actor:** Admissions Staff
- **Secondary Actors:** Physician, Patient, System Administrator (policy and access configuration only)
- **Description:** Enables Admissions Staff to manage pending examination requests, order them by priority, apply auditable corrections, and pass eligible requests to booking.
- **Preconditions:**
  1. Admissions Staff is authenticated and authorized.
  2. A valid patient and pending examination request are available.
  3. The priority policy is configured and active.
- **Postconditions:**
  1. The waitlist entry has an explicit state and queue position.
  2. Priority corrections and removals are auditable.
  3. Eligible requests can be passed to booking without losing priority context.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** Admissions Staff opens waitlist and priority management.
  2. **[Server]** The system retrieves pending requests and validates patient, examination, priority, and duplicate status.
  3. **[Client]** Admissions Staff reviews calculated priority and queue position.
  4. **[Client]** Admissions Staff confirms an entry or records an authorized correction with a reason.
  5. **[Server]** The server orders active entries using priority and waiting-time rules and records the audit event.
  6. **[Client]** Admissions Staff selects an eligible request for booking.
  7. **[Server]** The system updates the queue and transfers the request to the booking workflow.
- **Alternative / Exception Flows:**
  - **A1. Duplicate active request [Server]:** The system prevents a duplicate entry and displays the existing request.
  - **A2. Missing priority data [Server -> Client]:** The entry is marked incomplete and cannot be promoted.
  - **A3. Priority correction [Server]:** Original value, new value, reason, actor, and timestamp are stored.
  - **A4. Capacity unavailable [Server -> Client]:** The request remains waiting and its position is recalculated.
  - **A5. Unauthorized priority change [Server -> Client]:** The change is denied and the queue remains unchanged.

## RADIT Disciplines
- [x] Requirements: Specify waitlist intake, ordering, correction, and promotion.
- [x] Analysis: Define request, waitlist, and priority-policy boundaries ([analysis class diagram](../diagrams/UC-AAD-03/uc-aad-03-class-analysis.puml); communication diagrams: [normal](../diagrams/UC-AAD-03/uc-aad-03-comm-normal.puml), [A1](../diagrams/UC-AAD-03/uc-aad-03-comm-alt-a1.puml), [A2](../diagrams/UC-AAD-03/uc-aad-03-comm-alt-a2.puml), [A3](../diagrams/UC-AAD-03/uc-aad-03-comm-alt-a3.puml), [A4](../diagrams/UC-AAD-03/uc-aad-03-comm-alt-a4.puml), [A5](../diagrams/UC-AAD-03/uc-aad-03-comm-alt-a5.puml)).
- [x] Design: Define queue-ordering and audit interfaces (`WaitlistService`, `WaitlistPolicyGateway`, DTOs and `WaitlistErrorCode` in `sescam-common`; server [design class diagram](../diagrams/UC-AAD-03/uc-aad-03-class-design.puml) and [sequence diagram](../diagrams/UC-AAD-03/uc-aad-03-sequence-design.puml); client [design class diagram](../diagrams/UC-AAD-03/uc-aad-03-client-class-design.puml) and [sequence diagram](../diagrams/UC-AAD-03/uc-aad-03-client-sequence-design.puml)). PNG exports are next to each `.puml`.
- [x] Implementation: Implement waitlist and priority management services (`WaitlistServiceImpl` in `sescam-admissions`, `/api/v1/waitlist` in `sescam-server-app`, `/waitlist` view in `sescam-client-app`).
- [x] Testing: Test duplicate prevention, ordering, corrections, removals, and promotion (`WaitlistServiceImplTest`, `WaitlistEntryTest`, `WaitlistRestControllerTest`, `WaitlistContractsTest`, `WaitlistApiClientTest`, `WaitlistActionFormTest`, `WaitlistViewControllerTest`).

## Contracts and Interfaces
- `Client:` Admissions UI for waitlist review, priority correction, removal, and promotion.
- `Server:` Waitlist and priority service in `sescam-admissions`, REST endpoint in `sescam-server-app`.
- `Waitlist interface:` Pending-request intake, queue ordering, correction, removal, and promotion contract.
- `Booking interface:` Transfers an eligible request to the examination-booking service.
- `Errors:` `DUPLICATE_WAITLIST_ENTRY`, `MISSING_PRIORITY`, `INVALID_REQUEST_STATE`, `CAPACITY_UNAVAILABLE`, and `UNAUTHORIZED_OPERATION` are returned explicitly; no request is silently promoted or removed. Design adds `INVALID_WAITLIST_DATA` (missing reason or priority, invalid patient or examination, 400) and `WAITLIST_ENTRY_NOT_FOUND` (404).

## Acceptance Criteria
- [x] Pending examination requests can be received and displayed.
- [x] Active entries are ordered deterministically by priority and waiting time.
- [x] Corrections and removals require a reason and audit information.
- [x] Duplicate active entries are prevented.
- [x] Eligible requests can be transferred to booking with priority context intact.
- [x] System Administrator policy configuration remains separate from Admissions Staff queue operations.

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
