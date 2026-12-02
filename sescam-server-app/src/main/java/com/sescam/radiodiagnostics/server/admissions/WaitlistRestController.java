package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.CorrectPriorityRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistActionRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistEntryDTO;
import com.sescam.radiodiagnostics.common.admissions.WaitlistService;
import com.sescam.radiodiagnostics.common.admissions.WaitlistSnapshotDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints of UC-AAD-03 Manage Waitlist and Priority. The actor comes from the X-Actor-Id / X-Actor-Role
 * headers, as in the other admissions endpoints; all rules are applied by {@link WaitlistService}.
 */
@RestController
@RequestMapping("/api/v1/waitlist")
public class WaitlistRestController {

    private final WaitlistService waitlistService;

    public WaitlistRestController(WaitlistService waitlistService) {
        this.waitlistService = waitlistService;
    }

    /** Step 2: receives the new pending requests into the waitlist (explicit, so a GET never changes it). */
    @PostMapping("/intake")
    public ResponseEntity<IntakeResult> receivePendingRequests(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(new IntakeResult(waitlistService.receivePendingRequests(actorId, actorRole)));
    }

    /** Steps 1 and 3 (read-only): active entries in queue order, plus the requests that could not enter (A1). */
    @GetMapping
    public ResponseEntity<WaitlistSnapshotDTO> getWaitlist(
            @RequestParam(value = "modality", required = false) String modality,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(waitlistService.getWaitlist(modality, actorId, actorRole));
    }

    /** Step 4: confirm a WAITING entry. */
    @PostMapping("/{entryId}/confirm")
    public ResponseEntity<WaitlistEntryDTO> confirm(@PathVariable("entryId") String entryId,
            @RequestBody(required = false) VersionPayload payload,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        long version = payload == null ? 0L : payload.expectedVersion();
        return ResponseEntity.ok(waitlistService.confirmEntry(
                new WaitlistActionRequestDTO(entryId, version, null, actorId, actorRole)));
    }

    /** Step 4 / A3: authorized priority correction with a reason. */
    @PostMapping("/{entryId}/priority-corrections")
    public ResponseEntity<WaitlistEntryDTO> correctPriority(@PathVariable("entryId") String entryId,
            @RequestBody(required = false) CorrectionPayload payload,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        CorrectionPayload body = payload == null ? new CorrectionPayload(null, 0L, null) : payload;
        return ResponseEntity.ok(waitlistService.correctPriority(new CorrectPriorityRequestDTO(
                entryId, body.newPriority(), body.expectedVersion(), body.reason(), actorId, actorRole)));
    }

    /** Auditable removal of an active entry; the reason is mandatory. */
    @PostMapping("/{entryId}/remove")
    public ResponseEntity<WaitlistEntryDTO> remove(@PathVariable("entryId") String entryId,
            @RequestBody(required = false) RemovalPayload payload,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        RemovalPayload body = payload == null ? new RemovalPayload(0L, null) : payload;
        return ResponseEntity.ok(waitlistService.removeEntry(
                new WaitlistActionRequestDTO(entryId, body.expectedVersion(), body.reason(), actorId, actorRole)));
    }

    /** Steps 6-7: transfer a CONFIRMED entry to booking (UC-AAD-05). */
    @PostMapping("/{entryId}/transfer-to-booking")
    public ResponseEntity<WaitlistEntryDTO> transferToBooking(@PathVariable("entryId") String entryId,
            @RequestBody(required = false) VersionPayload payload,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        long version = payload == null ? 0L : payload.expectedVersion();
        return ResponseEntity.ok(waitlistService.transferToBooking(
                new WaitlistActionRequestDTO(entryId, version, null, actorId, actorRole)));
    }

    /** JSON answer of the intake: how many new entries were added. */
    public record IntakeResult(int added) { }

    /** JSON body of confirm and transfer. */
    public record VersionPayload(long expectedVersion) { }

    /** JSON body of a priority correction. */
    public record CorrectionPayload(PriorityLevel newPriority, long expectedVersion, String reason) { }

    /** JSON body of a removal. */
    public record RemovalPayload(long expectedVersion, String reason) { }
}
