# UC-PAT-04 – Consult My Follow-ups and Clinical Guidelines (C4 v1.3.0)

## Use Case
- **UC:** `UC-PAT-04`
- **RF:** `FR-PAT-16`, `FR-PAT-17`, `FR-PAT-18`, `FR-PAT-19`
- **Phase:** Late Construction
- **Iteration:** 4
- **Module:** `sescam-orders` (C4, v1.3.0)
- **Priority:** Low (ISO/IEC/IEEE 29148:2018 / Inherited from FR-PAT-16 and FR-PAT-17)
- **UML Relationships:**
  - Related Use Cases: UC-PHY-02 creates the periodic surveillance plans shown here; UC-ADM-01 maintains the clinical protocols and guidelines; once a follow-up is booked (UC-AAD-05) it is also shown in UC-PAT-01.
- **Dependencies:** FR-PAT-16 depends on FR-PAT-01 (UC-PAT-01) and FR-PHY-05 (UC-PHY-02).
- **Minutes:** [Meeting #4 Minutes](https://github.com/paticama/ISO26-ISO2-A1.01/wiki/Minutes-of-meetings#meeting-4-extraordinary-meeting--requisites-and-use-cases-restructuring)
- **GitHub Issue:** [#101](https://github.com/paticama/ISO26-ISO2-A1.01/issues/101)
- **Actor:** Patient
- **Secondary Actors:** None
- **Description:** Enables a patient to consult their planned follow-up examinations and periodic checkups, and the patient-facing clinical guidelines associated with each surveillance protocol.
- **Preconditions:**
  1. The patient is authenticated via corporate Single Sign-On (SSO).
  2. The patient is registered in the system (UC-AAD-01).
  3. Periodic surveillance plans and future scheduling requests are available from UC-PHY-02 (FR-PHY-05).
- **Postconditions:**
  1. The patient has consulted only their own follow-ups and the guidelines linked to them.
- **Main Success Scenario (Client–Server Interaction Flow):**
  1. **[Client]** The patient opens the *My Follow-ups* section of the patient portal.
  2. **[Server]** The system retrieves the surveillance plans of the authenticated patient: protocol (e.g., pulmonary nodule surveillance, oncological restaging, screening), examination type, recurrence interval, next due date, and status (`Planned`, `Pending Booking`, `Booked`, `Completed`).
  3. **[Client]** The system displays the follow-ups ordered by next due date.
  4. **[Client]** The patient selects a follow-up.
  5. **[Server]** The system returns the follow-up details and the list of published clinical guidelines associated with its protocol.
  6. **[Client]** The system displays the details and the guidelines.
  7. **[Client]** The patient selects a guideline.
  8. **[Server]** The system returns the guideline content with its version and publication date.
  9. **[Client]** The system displays the guideline.
- **Alternative / Exception Flows:**
  - **A1. No follow-ups [Server -> Client]:** The system informs the patient that no periodic follow-up is planned.
  - **A2. Follow-up already booked [Client]:** The system shows the booked appointment and links to it in UC-PAT-01.
  - **A3. No guideline associated [Server -> Client]:** The system informs the patient that no guideline is available for this protocol.
  - **A4. Guideline withdrawn or updated [Server]:** Only the current published version is shown.
  - **A5. Follow-up not owned by the patient [Server -> Client]:** Access is denied and the attempt is audited.

## RADIT Disciplines
- [x] Requirements: Specify follow-up consultation and guideline display.
- [x] Analysis: Define read access from the patient views to `sescam-orders` and `sescam-catalogue` ([Activity Diagram](../diagrams/UC-PAT-04/uc-pat-04-activity.puml), [Analysis Class Diagram](../diagrams/UC-PAT-04/uc-pat-04-class-analysis.puml), [Normal Communication](../diagrams/UC-PAT-04/uc-pat-04-comm-normal.puml), [Alternative Flows A1–A5](../diagrams/UC-PAT-04/uc-pat-04-comm-alt.puml)). Each diagram has its rendered `.png` next to the `.puml`.
- [x] Design: Define follow-up and guideline DTOs and read-only query interfaces ([Server Design Class](../diagrams/UC-PAT-04/uc-pat-04-class-design.puml), [Server Sequence](../diagrams/UC-PAT-04/uc-pat-04-sequence-design.puml), [Client Design Class](../diagrams/UC-PAT-04/uc-pat-04-client-class-design.puml), [Client Sequence](../diagrams/UC-PAT-04/uc-pat-04-client-sequence-design.puml)). Each diagram has its rendered `.png` next to the `.puml`.
- [x] Implementation: Implement the patient follow-up service and portal views (`sescam-orders` `v1.3.0`, `sescam-server-app`, and `sescam-client-app`).
- [x] Testing: Tests for ownership, status display, booked-follow-up linking, guideline versioning, and client portal views.

## Contracts and Interfaces
- `Client:` Patient portal (web and mobile) for follow-up list, details, and guidelines (`/follow-ups`).
- `Server:` `PatientFollowUpService` / `PatientFollowUpServiceImpl` in `sescam-orders` (`v1.3.0`), REST API in `sescam-server-app` (`/api/v1/my-follow-ups`, `/api/v1/my-follow-ups/{planId}`, `/api/v1/my-follow-ups/{planId}/guidelines/{guidelineId}`).
- `Surveillance interface:` Read-only access to surveillance plans created in UC-PHY-02 (`SurveillancePlanRepository.findByPatientId`), enriched with linked bookings via the `FollowUpBookingLookupGateway` port (C5).
- **Known limitation (A2 linked appointment):** Admissions (C5) currently books only `DiagnosticOrder`s created through UC-PHY-01 (`ORD-...`), and no order keeps a reference to the surveillance plan (`SVP-...`) and follow-up occurrence it fulfils. Until C4 and C5 agree at the team meeting how a due follow-up becomes a bookable order that retains its plan reference, the server wires `NoOpFollowUpBookingLookupGateway` and linked appointments (`linkedBookingId` / `linkedAppointment`) are not available in the running application. Once agreed, only the server adapter needs to change.
- `Protocol catalogue interface:` Read-only `ClinicalGuidelineService` (`common.catalogue`, C2) returning only current `PUBLISHED` guidelines.
- `Errors:` `FOLLOW_UP_NOT_FOUND` (404), `GUIDELINE_NOT_FOUND` (404), and `ACCESS_DENIED` (403) are returned explicitly; no error is treated as success.

## Acceptance Criteria
- [x] The patient sees only their own follow-ups; any attempt to access another patient's follow-up is denied and audited.
- [x] Each follow-up shows protocol, examination type, interval, next due date, and status.
- [x] Booked follow-ups link to the corresponding appointment.
- [x] Only published guidelines associated with the follow-up's protocol are shown, in their current version.

## Decisions (DECISIONS.md)
- See [DECISIONS.md](../../DECISIONS.md).
- Operational assumption: patient-facing guidelines are informational content approved by the service; they do not replace clinical advice.

## Effort Estimation
- **Estimated effort without AI:** 6 hours
- **Estimated effort with AI (Copilot):** 3.5 hours
- **Estimated effort with AI + 25% safety margin:** 4.38 hours

---

<div align="center">
  <sub>Software Engineering II • Superior School of Informatics (ESI) • University of Castilla-La Mancha (UCLM)</sub>
</div>
