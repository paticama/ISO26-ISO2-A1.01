# UC-AAD-04 – Client Diagrams

These diagrams cover the admissions client responsibilities and its contract with the dedicated worklist API. The server remains the authorization and transition authority; the client mirrors the documented role and state rules for a usable interface.

## Client interaction and role gates

```mermaid
sequenceDiagram
    autonumber
    actor Staff as Authorized staff
    participant UI as Worklist UI
    participant Client as BookingApiClient
    participant API as WorklistRestController
    participant Service as WorklistService
    Staff->>UI: Select date and optional filters
    UI->>Client: listWorklist(date, resourceId, modality, WorklistStatus)
    Client->>API: GET /api/v1/worklist?date&resourceId&modality&status
    Note over Client,API: X-Actor-Id and X-Actor-Role headers
    API->>Service: getDailyWorklist(filters, actorId, actorRole)
    Service-->>API: WorklistItemDTO[] (bookingStatus + operationalStatus)
    API-->>Client: 200 OK
    Client-->>UI: Populate worklist; filter by operational status
    UI-->>Staff: Display current operational worklist
    Note over UI,Staff: View roles mirror canViewDailyWorklist: admissions, administrative, receptionist, physician, radiologist, medical, technician
```

## Status action and A3 feedback

```mermaid
sequenceDiagram
    autonumber
    actor Staff as Admissions Staff
    participant UI as Worklist UI
    participant Client as BookingApiClient
    participant API as WorklistRestController
    participant Service as WorklistService
    Staff->>UI: Choose one of the displayed permitted next states
    UI->>Client: updateWorklistStatus(bookingId, nextStatus, expectedVersion, reason)
    Client->>API: PUT /api/v1/worklist/{bookingId}/status
    Note over Client,API: JSON status, expectedVersion, reason + actor headers
    API->>Service: updateStatus(request)
    Service->>Service: authorize, check version, validate transition
    alt update accepted
        Service-->>API: updated WorklistItemDTO
        API-->>Client: 200 OK
        Client-->>UI: Refresh entries and show success
    else A3 invalid transition
        Service-->>API: INVALID_STATUS_TRANSITION
        API-->>Client: 409 Conflict
        Client-->>UI: Show error and permitted states; do not imply success
    else A4 stale version
        Service-->>API: STALE_WORKLIST_DATA
        API-->>Client: 409 Conflict
        Client-->>UI: Ask user to refresh
    else view-only or unauthorized role
        Service-->>API: UNAUTHORIZED_SCOPE
        API-->>Client: 403 Forbidden
        Client-->>UI: Deny operation
    end
```

## Operational status transition table

| Current `WorklistStatus` | Permitted next states |
| --- | --- |
| `SCHEDULED` | `ARRIVED`, `EXCEPTION` |
| `ARRIVED` | `IN_PROGRESS`, `EXCEPTION` |
| `IN_PROGRESS` | `COMPLETED`, `EXCEPTION` |
| `EXCEPTION` | `ARRIVED`, `IN_PROGRESS`, `COMPLETED` |
| `COMPLETED` | None (terminal) |

`BookingStatus` describes the appointment lifecycle and is shown separately; it is not used for worklist filtering or status updates.
