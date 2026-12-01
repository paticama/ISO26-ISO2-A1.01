package com.sescam.radiodiagnostics.server.admissions;

import com.sescam.radiodiagnostics.common.admissions.UpdateWorklistStatusRequestDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistItemDTO;
import com.sescam.radiodiagnostics.common.admissions.WorklistService;
import com.sescam.radiodiagnostics.common.admissions.WorklistStatus;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/** REST endpoints for daily worklist consultation and operational status updates. */
@RestController
@RequestMapping("/api/v1/worklist")
public class WorklistRestController {
    private final WorklistService worklistService;
    public WorklistRestController(WorklistService worklistService) { this.worklistService = worklistService; }

    @GetMapping
    public ResponseEntity<List<WorklistItemDTO>> getDailyWorklist(
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(value = "resourceId", required = false) String resourceId,
            @RequestParam(value = "modality", required = false) String modality,
            @RequestParam(value = "status", required = false) WorklistStatus status,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        return ResponseEntity.ok(worklistService.getDailyWorklist(date, resourceId, modality, status, actorId, actorRole));
    }

    @PutMapping("/{bookingId}/status")
    public ResponseEntity<WorklistItemDTO> updateStatus(@PathVariable("bookingId") String bookingId,
            @RequestBody(required = false) StatusPayload payload,
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        if (payload == null) payload = new StatusPayload(null, 0L, null);
        return ResponseEntity.ok(worklistService.updateStatus(new UpdateWorklistStatusRequestDTO(
                bookingId, payload.status(), payload.expectedVersion(), payload.reason(), actorId, actorRole)));
    }

    public record StatusPayload(WorklistStatus status, long expectedVersion, String reason) { }
}
