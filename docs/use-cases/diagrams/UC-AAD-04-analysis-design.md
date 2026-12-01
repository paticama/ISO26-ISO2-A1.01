# UC-AAD-04 – Analysis and Design Diagrams

These diagrams document the current UC-AAD-04 worklist implementation. The worklist is a booking-keyed projection: booking data remains authoritative, and cancelled bookings are removed from the daily view.

## Class diagram

```mermaid
classDiagram
    class WorklistRestController {
      +getDailyWorklist(date, resourceId, modality, status, actorId, actorRole)
      +updateStatus(bookingId, payload, actorId, actorRole)
    }
    class WorklistService {
      <<interface>>
      +getDailyWorklist(date, resourceId, modality, status, actorId, actorRole)
      +updateStatus(request)
    }
    class WorklistServiceImpl {
      +getDailyWorklist(...)
      +updateStatus(request)
      -synchronizeAllBookings()
    }
    class BookingRepository {
      <<interface>>
      +findAll()
      +findById(bookingId)
    }
    class WorklistRepository {
      <<interface>>
      +save(item)
      +findByBookingId(bookingId)
      +remove(bookingId)
      +findByDate(date)
    }
    class Booking {
      +bookingId
      +status
      +scheduledStart
      +scheduledEnd
      +version
    }
    class WorklistItem {
      +bookingId
      +operationalStatus
      +version
      +history
      +synchronize(booking, changedAt)
      +updateStatus(...)
    }
    class WorklistStatusChangeDTO {
      +fromStatus
      +toStatus
      +actorId
      +reason
      +changedAt
    }
    class AccessControlService {
      <<interface>>
      +canViewDailyWorklist(actorId, role)
      +canUpdateDailyWorklist(actorId, role)
    }
    class AuditService {
      <<interface>>
      +recordEvent(event)
    }
    WorklistRestController --> WorklistService
    WorklistServiceImpl ..|> WorklistService
    WorklistServiceImpl --> BookingRepository
    WorklistServiceImpl --> WorklistRepository
    WorklistServiceImpl --> AccessControlService
    WorklistServiceImpl --> AuditService
    BookingRepository o-- Booking
    WorklistRepository o-- WorklistItem
    WorklistServiceImpl ..> WorklistItem : synchronize / transition
    WorklistItem *-- WorklistStatusChangeDTO : history
```

## Communication diagram – normal flow

```mermaid
sequenceDiagram
    autonumber
    actor Staff as Admissions Staff / Medical Staff
    participant UI as Worklist UI
    participant API as WorklistRestController
    participant S as WorklistServiceImpl
    participant A as AccessControlService
    participant B as BookingRepository
    participant W as WorklistRepository
    participant Audit as AuditService
    Staff->>UI: Select date and filters / open worklist
    UI->>API: GET /api/v1/worklist?date&resourceId&modality&status
    API->>S: getDailyWorklist(filters, actorId, role)
    S->>A: canViewDailyWorklist(actorId, role)
    A-->>S: authorized
    S->>B: findAll()
    B-->>S: current bookings
    S->>W: synchronize / remove cancelled entries
    S->>W: findByDate(date)
    W-->>S: active worklist entries
    S->>Audit: WORKLIST_VIEWED
    S-->>API: filtered WorklistItemDTO list
    API-->>UI: 200 OK + current list
    UI-->>Staff: Display worklist
    Staff->>UI: Change operational status with expected version
    UI->>API: PUT /api/v1/worklist/{bookingId}/status
    API->>S: updateStatus(request)
    S->>A: canUpdateDailyWorklist(actorId, role)
    A-->>S: authorized
    S->>W: findByBookingId(bookingId)
    S->>S: validate transition and append actor/time/reason history
    S->>W: save(updated item)
    S->>Audit: WORKLIST_STATUS_UPDATED
    S-->>API: updated WorklistItemDTO
    API-->>UI: 200 OK
```

## Communication diagram – A1: appointment cancelled

```mermaid
sequenceDiagram
    autonumber
    participant BookingFlow as Booking / cancellation flow
    participant B as BookingRepository
    participant S as WorklistServiceImpl
    participant W as WorklistRepository
    participant UI as Worklist UI
    BookingFlow->>B: save booking with CANCELLED status
    UI->>S: getDailyWorklist(date, filters, actor)
    S->>B: findAll()
    B-->>S: cancelled booking
    S->>W: remove(bookingId)
    S->>W: findByDate(date)
    W-->>S: active entries only
    S-->>UI: list without cancelled booking
```

## Communication diagram – A2: appointment rescheduled

```mermaid
sequenceDiagram
    autonumber
    participant BookingFlow as Booking / reschedule flow
    participant B as BookingRepository
    participant S as WorklistServiceImpl
    participant W as WorklistRepository
    participant UI as Worklist UI
    BookingFlow->>B: save booking with new date, time or resource
    UI->>S: getDailyWorklist(newDate, filters, actor)
    S->>B: findAll()
    B-->>S: rescheduled booking and new version
    S->>W: findByBookingId(bookingId)
    W-->>S: existing keyed projection
    S->>S: synchronize booking fields; retain booking key
    S->>W: save(existing item)
    S-->>UI: one entry at the new schedule
```

## Communication diagram – A3: invalid status transition

```mermaid
sequenceDiagram
    autonumber
    actor Staff
    participant UI as Worklist UI
    participant API as WorklistRestController
    participant S as WorklistServiceImpl
    participant W as WorklistRepository
    participant Audit as AuditService
    Staff->>UI: Select disallowed status
    UI->>API: PUT status with bookingId and expectedVersion
    API->>S: updateStatus(request)
    S->>W: findByBookingId(bookingId)
    S->>S: validate transition
    S->>Audit: WORKLIST_INVALID_TRANSITION
    S-->>API: INVALID_STATUS_TRANSITION
    API-->>UI: 409 Conflict
    UI-->>Staff: Show rejection and permitted states
```

## Communication diagram – A4: stale data

```mermaid
sequenceDiagram
    autonumber
    actor Staff
    participant UI as Worklist UI
    participant API as WorklistRestController
    participant S as WorklistServiceImpl
    participant W as WorklistRepository
    participant Audit as AuditService
    Staff->>UI: Submit status using old version
    UI->>API: PUT status with stale expectedVersion
    API->>S: updateStatus(request)
    S->>W: findByBookingId(bookingId)
    W-->>S: current version
    S->>S: compare expectedVersion; reject mismatch
    S->>Audit: WORKLIST_STALE_UPDATE
    S-->>API: STALE_WORKLIST_DATA
    API-->>UI: 409 Conflict
    UI-->>Staff: Reload current worklist; no success implied
```

## Communication diagram – A5: unauthorized scope

```mermaid
sequenceDiagram
    autonumber
    actor User as Unauthorized actor
    participant UI as Worklist UI
    participant API as WorklistRestController
    participant S as WorklistServiceImpl
    participant A as AccessControlService
    participant Audit as AuditService
    User->>UI: Request worklist or status update
    UI->>API: GET or PUT with actor context
    API->>S: request(filters / status)
    S->>A: check view or update permission
    A-->>S: denied
    S->>Audit: WORKLIST_ACCESS_DENIED
    S-->>API: UNAUTHORIZED_SCOPE
    API-->>UI: 403 Forbidden
    UI-->>User: Deny access
```

## Sequence diagram – status update with optimistic versioning

```mermaid
sequenceDiagram
    autonumber
    actor Staff as Admissions Staff
    participant Client as Worklist Client
    participant Controller as WorklistRestController
    participant Service as WorklistServiceImpl
    participant Access as AccessControlService
    participant Booking as BookingRepository
    participant Repo as WorklistRepository
    participant Audit as AuditService
    Staff->>Client: Choose status and enter reason if needed
    Client->>Controller: PUT /api/v1/worklist/{bookingId}/status
    Note over Client,Controller: Payload includes status, expectedVersion, reason
    Controller->>Service: updateStatus(UpdateWorklistStatusRequestDTO)
    Service->>Access: canUpdateDailyWorklist(actorId, actorRole)
    alt unauthorized
      Access-->>Service: false
      Service->>Audit: WORKLIST_ACCESS_DENIED
      Service-->>Controller: UNAUTHORIZED_SCOPE
      Controller-->>Client: 403 Forbidden
    else authorized
      Access-->>Service: true
      Service->>Booking: findById(bookingId)
      Booking-->>Service: current booking
      Service->>Repo: findByBookingId(bookingId)
      Repo-->>Service: current item and version
      Service->>Service: validate booking active and transition allowed
      Service->>Service: compare expectedVersion
      alt stale version or invalid transition
        Service->>Audit: record rejection
        Service-->>Controller: STALE_WORKLIST_DATA or INVALID_STATUS_TRANSITION
        Controller-->>Client: 409 Conflict
      else valid transition
        Service->>Service: update status; append actor, timestamp, reason
        Service->>Repo: save(item)
        Service->>Audit: WORKLIST_STATUS_UPDATED
        Service-->>Controller: updated WorklistItemDTO
        Controller-->>Client: 200 OK + updated item/version/history
      end
    end
```
