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
- **Primary Actor:** Admissions Staff
- **Secondary Actors:** Medical staff (Physician, Radiologist, Medical Staff, Technician), Administrative Staff and Receptionist for worklist viewing; System Administrator (configuration and access only)
- **Description:** Enables Admissions Staff to build and maintain the daily worklist from appointments and make the current operational workload available to server-authorized medical and administrative staff.
- **Preconditions:**
  1. The actor is authenticated and authorized for the requested worklist action.
  2. Current appointments and schedule data are available.
  3. The operational date and the actor's authorized scope are known to the server.
- **Postconditions:**
  1. The worklist reflects current appointment and schedule data.
  2. Cancellation, rescheduling, and operational status changes are auditable.
  3. Authorized staff can consult the current daily workload.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** An authorized user selects a date and optional resource, modality, and operational-status filters.
  2. **[Client -> Server]** The UI calls `GET /api/v1/worklist` with filters and actor headers; it does not use the booking endpoint for worklist access.
  3. **[Server]** The worklist service checks `canViewDailyWorklist`, synchronizes booking-derived fields, applies filters, and returns `WorklistItemDTO` entries.
  4. **[Client]** Admissions Staff sees the distinct booking and operational statuses and may select a permitted operational next state; the client submits `PUT /api/v1/worklist/{bookingId}/status` with status, expected version, reason, and actor headers. Medical staff and other view-only roles can consult but cannot update status.
  5. **[Server]** The service checks `canUpdateDailyWorklist`, validates the transition and version, records status history, and returns the updated entry. The UI refreshes the worklist and reports success only after the server responds successfully.
- **Alternative / Exception Flows:**
  - **A1. Appointment cancelled [Server -> Client]:** The server removes the cancelled appointment from the active worklist; refresh shows the current entries.
  - **A2. Appointment rescheduled [Server -> Client]:** The server synchronizes the existing booking-keyed entry to its new schedule without duplication.
  - **A3. Invalid status transition [Server -> Client]:** The server rejects the update. The client shows the error and the permitted next states for the current operational status; no success is implied.
  - **A4. Stale data [Server -> Client]:** The client reports stale state and asks the user to refresh; it does not imply a successful update.
  - **A5. Unauthorized scope [Server -> Client]:** The server denies access or update according to the same role policies enforced by its worklist service.

## RADIT Disciplines
- [x] Requirements: Specify daily worklist generation and operational status handling.
- [x] Analysis: Booking lifecycle and operational worklist status are separate; the worklist is a booking-keyed projection synchronized by the server.
- [x] Design: `WorklistService`, `WorklistItemDTO`, `WorklistStatus`, the status-update request, and versioned transition history define the contract.
- [x] Implementation: Dedicated worklist API, authorized client views, filters, status update action, and error handling are implemented.
- [x] Testing: Coverage includes API paths, filters, operational status, status update payloads, actor headers, and view/update role checks.

## Contracts and Interfaces
- **Client:** Admissions worklist UI with view access for server-recognized admissions, administrative, receptionist, physician, radiologist, medical, and technician role families.
- **Server:** `WorklistService` in `sescam-admissions`, exposed by `WorklistRestController` in `sescam-server-app`.
- **Read API:** `GET /api/v1/worklist?date=&resourceId=&modality=&status=`; `status` is `WorklistStatus`.
- **Update API:** `PUT /api/v1/worklist/{bookingId}/status` with `{ "status", "expectedVersion", "reason" }`; actor context is passed in `X-Actor-Id` and `X-Actor-Role` headers.
- **Statuses:** Operational `SCHEDULED`, `ARRIVED`, `IN_PROGRESS`, `COMPLETED`, `EXCEPTION` are distinct from booking lifecycle statuses. Permitted transitions: `SCHEDULED -> ARRIVED|EXCEPTION`; `ARRIVED -> IN_PROGRESS|EXCEPTION`; `IN_PROGRESS -> COMPLETED|EXCEPTION`; `EXCEPTION -> ARRIVED|IN_PROGRESS|COMPLETED`; `COMPLETED` is terminal.
- **Authorization:** View permissions mirror `AccessControlService.canViewDailyWorklist`; status updates mirror `canUpdateDailyWorklist` and are limited to admissions/administrative/receptionist roles.
- **Errors:** `STALE_WORKLIST_DATA`, `INVALID_STATUS_TRANSITION`, `APPOINTMENT_NOT_FOUND`, and `UNAUTHORIZED_SCOPE` are returned explicitly. Failed updates do not appear successful.

## Acceptance Criteria
- [x] The worklist is built from active appointments and synchronized without duplicate entries.
- [x] Changes, cancellations, and reschedules are reflected by the server.
- [x] Entries can be filtered by date, resource, modality, and operational status within the authorized scope.
- [x] The UI displays operational `WorklistStatus` separately from `BookingStatus`.
- [x] Only valid operational status transitions are offered and accepted; A3 feedback shows permitted states.
- [x] Medical staff and all other server-authorized roles can consult the current worklist; only server-authorized update roles can change status.
- [x] System Administrator configuration remains separate from daily operational actions.

## Analysis and Design Diagrams
- [Client diagrams](diagrams/UC-AAD-04-client.md) show UI/API read and update flows, role gates, operational states, and A3 handling.
- [Server class, communication, and sequence diagrams](diagrams/UC-AAD-04-analysis-design.md) document the service implementation.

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
