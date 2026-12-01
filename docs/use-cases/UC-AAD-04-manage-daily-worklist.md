# UC-AAD-04 – Manage Daily Worklist (C5 v1.3.0)

## Use Case
- **UC:** `UC-AAD-04`
- **RF:** `FR-AAD-08`
- **Phase:** Construction
- **Iteration:** 3
- **Priority:** Medium
- **Module:** `sescam-admissions` (C5, v1.3.0)
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#87](https://github.com/paticama/ISO26-ISO2-A1.01/issues/87)
- **Actor:** Admissions Staff
- **Secondary Actors:** Medical staff, System Administrator (configuration and access only)
- **Description:** Enables Admissions Staff to build and maintain the daily worklist from confirmed appointments and make the current operational workload available to authorized medical staff.
- **Preconditions:**
  1. Admissions Staff is authenticated and authorized.
  2. Confirmed appointments and current schedule data are available.
  3. The operational date and authorized scope are configured.
- **Postconditions:**
  1. The worklist reflects the current confirmed appointment state.
  2. Cancellations, reschedules, and operational status changes are auditable.
  3. Medical staff can consult the authorized daily workload.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** Admissions Staff selects an operational date and opens the daily worklist.
  2. **[Server]** The system loads confirmed appointments and current schedule data.
  3. **[Server]** The system orders entries by time, priority, resource, and configured rules.
  4. **[Client]** Admissions Staff filters the worklist and records an allowed operational status or exception.
  5. **[Server]** The server validates the transition, records actor and timestamp, and refreshes the worklist.
  6. **[Client]** Medical staff consults the current worklist within the authorized scope.
- **Alternative / Exception Flows:**
  - **A1. Appointment cancelled [Server]:** The entry is removed or marked according to policy and the cancellation is recorded.
  - **A2. Appointment rescheduled [Server]:** The entry is moved to the new date and time and its history is preserved.
  - **A3. Invalid status transition [Server -> Client]:** The system rejects the transition and shows permitted states.
  - **A4. Stale data [Server -> Client]:** The system indicates unavailable or stale data and does not imply a successful update.
  - **A5. Unauthorized scope [Server -> Client]:** The system denies access outside the actor's authorized worklist.

## RADIT Disciplines
- [x] Requirements: Specify daily worklist generation and operational status handling.
- [x] Analysis: Booking is the source of appointment lifecycle and schedule data; `WorklistItem` is a keyed, synchronized projection, one item per booking.
- [x] Design: `WorklistService`, `WorklistItemDTO`, `WorklistStatus`, the worklist repository, and versioned status-transition history define the contract.
- [x] Implementation: Generation, filtering, booking synchronization, status transitions, audit, authorization, REST API, and error mapping are implemented.
- [x] Testing: Service and MockMvc tests cover generation, filtering, cancellation, rescheduling, status validation, stale updates, authorization, and error mapping.

## Contracts and Interfaces
- `Client:` Admissions UI and Medical Staff worklist view.
- `Server:` `WorklistService` in `sescam-admissions`, REST endpoint in `sescam-server-app`.
- `Worklist interface:` Generates and filters current entries from active confirmed/booked appointments.
- `Booking interface:` Reads booking state and synchronizes cancellation and rescheduling changes.
- `Errors:` `STALE_WORKLIST_DATA`, `INVALID_STATUS_TRANSITION`, `APPOINTMENT_NOT_FOUND`, and `UNAUTHORIZED_SCOPE` are returned explicitly.

## Acceptance Criteria
- [x] The worklist is built from confirmed appointments.
- [x] Changes, cancellations, and reschedules are reflected without duplicate entries.
- [x] Entries can be filtered within the authorized scope.
- [x] Only valid operational status transitions are accepted.
- [x] Medical staff can access the current worklist permitted to them.
- [x] System Administrator configuration remains separate from daily operational actions.

## Analysis and Design Diagrams
- [Server class, communication (normal and A1–A5), and sequence diagrams](diagrams/UC-AAD-04-analysis-design.md).
- [Client diagrams](diagrams/UC-AAD-04-client.md) show UI/API read and update flows, role gates, operational states, and A3 handling.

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