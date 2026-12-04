# UC-PHY-03 – Manage Orders and Consult Clinical Execution Schedules (C4 v1.2.0)

## Use Case
- **UC:** `UC-PHY-03`
- **RF:** `FR-PHY-06`, `FR-PHY-07`, `FR-PHY-08`
- **Phase:** Construction
- **Iteration:** 3
- **Module:** `sescam-orders` (C4, v1.2.0)
- **Priority:** Medium (ISO/IEC/IEEE 29148:2018)
- **Dependencies:** FR-PHY-08 depends on FR-PHY-07 and FR-ADM-13 (UC-ADM-03).
- **UML Relationships:**
  - Extended by: Mandatory Order Cancellation Audit [Condition: If cancellation requested]
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#21](https://github.com/paticama/ISO26-ISO2-A1.01/issues/21)
- **Actor:** Physician
- **Secondary Actors:** Administrative / Admissions System
- **Description:** Allows the physician to track and manage the fulfillment status of their prescribed diagnostic orders and consult available clinical execution schedules.
- **Preconditions:**
  1. The physician is authenticated in the system via SSO.
  2. The UC-ADM-03 audit service (FR-ADM-13) is available for recording order status changes.
- **Postconditions:**
  1. The physician consults updated order statuses and calendar schedule availability.
  2. If requested, an unexecuted pending order is updated or cancelled with an auditable justification.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** The physician accesses the order tracking and schedule consultation view.
  2. **[Server]** The system retrieves and returns all diagnostic orders prescribed by the physician, indicating current statuses (`Ordered`, `Scheduled`, `Completed`, `Reported`, `Cancelled`).
  3. **[Client]** The physician applies filters (status, date range, patient) and selects a specific order to inspect its tracking history and assigned appointment slot.
  4. **[Client]** The physician requests to view clinical execution schedules.
  5. **[Server]** The system queries and returns calendar schedule availability across imaging modalities and technical examination rooms.
  6. **[Client]** Renders the schedule matrix and room availability calendars.
- **Alternative / Exception Flows:**
  - **3a. Modify or cancel pending order [Client -> Server]:** If a procedure has not yet been executed, the physician modifies its priority/clinical details or cancels the order, submitting an explicit cancellation rationale. The server writes an immutable audit record and frees the allocated slot in Admissions.

## RADIT Disciplines
- [x] Requirements: Specify order status tracking, modality schedule queries, and order modification/cancellation.
- [x] Analysis: [analysis class diagram](../diagrams/UC-PHY-03/uc-phy-03-class-analysis.puml) (`DiagnosticOrder` with its tracking history and assigned appointment in C4; bookings stay in C5, schedules in C3 and executions and reports in C7) and communication diagrams ([normal](../diagrams/UC-PHY-03/uc-phy-03-comm-normal.puml), [3a, modify or cancel](../diagrams/UC-PHY-03/uc-phy-03-comm-alt.puml)). The status synchronization sequence is in the [sequence diagram](../diagrams/UC-PHY-03/uc-phy-03-sequence-design.puml).
- [x] Design: query interfaces and DTOs in `sescam-common` (see Contracts below); server [design class diagram](../diagrams/UC-PHY-03/uc-phy-03-class-design.puml) and [sequence diagrams](../diagrams/UC-PHY-03/uc-phy-03-sequence-design.puml) (cancel, modify, execution schedules, status synchronization); client [design class diagram](../diagrams/UC-PHY-03/uc-phy-03-client-class-design.puml) and [sequence diagram](../diagrams/UC-PHY-03/uc-phy-03-client-sequence-design.puml).
- [x] Implementation: server slice (`sescam-orders` 1.2.0 + `OrderTrackingRestController` and the event bridge) and client slice (`sescam-client-app`: `/orders/tracking`, `/orders/tracking/{orderId}` with the 3a forms, and `/orders/schedules`).
- [x] Testing: JUnit 5 + Mockito, one test per acceptance criterion and per alternative flow, JaCoCo ≥ 80% (orders 99%, server orders package 96%, client tracking classes 99.6%).

## Contracts and Interfaces
- `Tracking interface:` `com.sescam.radiodiagnostics.common.orders.OrderTrackingService` (C4): `listMyOrders(OrderFilterDTO)`, `getOrderTracking(orderId)`, `updatePendingOrder(UpdateOrderRequestDTO)`, `cancelOrder(CancelOrderRequestDTO)`, `consultExecutionSchedules(ExecutionScheduleQueryDTO)`. A physician only sees and manages the orders they prescribed.
- DTOs in `common.orders`: `OrderFilterDTO` (status, date range, patient, modality, priority), `OrderTrackingDTO` (order, assigned appointment, history, modifiable), `OrderHistoryEntryDTO`, `AssignedAppointmentDTO`, `UpdateOrderRequestDTO`, `CancelOrderRequestDTO`, `ExecutionScheduleQueryDTO` (at most 14 days), `ExecutionScheduleDTO` (room, modality, time window and free capacity).
- Status mapping of this spec to `OrderStatus`: `Ordered` = `PENDING_SCHEDULING`, `Scheduled` = `SCHEDULED`, `Completed` = `EXECUTED_PENDING_REPORT` (or `INCOMPLETE_INCIDENT` when the procedure was aborted), `Reported` = `REPORTED`, `Cancelled` = `CANCELLED`. Only `PENDING_SCHEDULING` and `SCHEDULED` orders can be modified or cancelled; both need a reason and the order version (optimistic locking).
- Status synchronization (secondary actor: admissions): `OrderStatusSync`, fed by `OrderStatusEventBridge` in the server app from the existing publishers (ADR-014): `BookingChangedEvent` of C5 (booked, rescheduled or confirmed assigns the slot, cancelled releases it), `ProcedureExecutionEvent` and `ReportAvailabilityEvent` of C7 (addenda ignored). Best effort: a failure in C4 never breaks the booking, the execution or the report.
- Slot release (3a): outbound port `OrderBookingGateway`, implemented in the server app by `BookingServiceOrderGateway` over `BookingService.cancelBooking` of C5 (called as the orders system). If admissions refuses, the order is not cancelled.
- Schedules (C3): `ScheduleService.searchSchedules` per day, filtered by modality and room location.
- Audit (C1, NFR-11, extension "Mandatory Order Cancellation Audit"): `ORDER_MODIFIED` and `ORDER_CANCELLED` with previous and new values are recorded before anything changes; refusals (`ORDER_MODIFICATION_REJECTED`, `ORDER_CANCELLATION_REJECTED`, `ORDER_ACCESS_DENIED`, `ORDER_NOT_FOUND`) and `ORDER_CANCELLATION_FAILED` are recorded best effort; consultations are recorded as `ORDERS_TRACKING_VIEWED` and `ORDER_TRACKING_VIEWED`.
- `Errors:` 400 `INVALID_DATA` (missing reason, nothing to change, bad dates or range over 14 days), 403 `FORBIDDEN`, 404 `ORDER_NOT_FOUND`, 409 `ORDER_NOT_MODIFIABLE` (executed, reported or cancelled) / `CONCURRENT_MODIFICATION` / `APPOINTMENT_NOT_RELEASED` / `SCHEDULES_UNAVAILABLE`.
- REST API (server-app): `GET /api/v1/orders?status&from&to&patientId&modality&priority`, `GET /api/v1/orders/{orderId}`, `PATCH /api/v1/orders/{orderId}` (`expectedVersion`, `priority`, `clinicalIndication`, `clinicalJustification`, `reason`), `POST /api/v1/orders/{orderId}/cancel` (`expectedVersion`, `reason`), `GET /api/v1/orders/execution-schedules?from&to&modality&locationId`.
- Known limitation: admissions still books against its `PendingOrderGateway` stand-in (UC-AAD-05), so in the running app bookings only reach C4 orders once that gateway reads real orders.
- Analysis and design diagrams: [`docs/diagrams/UC-PHY-03/`](../diagrams/UC-PHY-03/)

## Acceptance Criteria
- [x] Executed orders cannot be cancelled or modified.
- [x] Cancellation releases scheduled appointment slots and logs audit trail.

## Decisions (DECISIONS.md)
- Complies with **ADR-003** and **ADR-006**.

## Effort Estimation
- **Estimated effort without AI:** 6 hours
- **Estimated effort with AI (Copilot):** 2.5 hours
- **Estimated effort with AI + 25% safety margin:** 3.13 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
