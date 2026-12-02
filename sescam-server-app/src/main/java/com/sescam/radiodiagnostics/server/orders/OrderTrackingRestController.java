package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.CancelOrderRequestDTO;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleDTO;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleQueryDTO;
import com.sescam.radiodiagnostics.common.orders.OrderFilterDTO;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingService;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.UpdateOrderRequestDTO;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * REST API for UC-PHY-03: Manage Orders and Consult Clinical Execution Schedules.
 */
@RestController
@RequestMapping("/api/v1/orders")
public class OrderTrackingRestController {

    private final OrderTrackingService trackingService;

    public OrderTrackingRestController(OrderTrackingService trackingService) {
        this.trackingService = trackingService;
    }

    /** Steps 2-3: the physician's orders, filtered. */
    @GetMapping
    public ResponseEntity<List<OrderResponseDTO>> listMyOrders(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @RequestParam(value = "status", required = false) OrderStatus status,
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "patientId", required = false) String patientId,
            @RequestParam(value = "modality", required = false) ModalityType modality,
            @RequestParam(value = "priority", required = false) PriorityLevel priority) {
        return ResponseEntity.ok(trackingService.listMyOrders(
                new OrderFilterDTO(status, from, to, patientId, modality, priority), actorId, actorRole));
    }

    /** Steps 4-5: availability of the room and equipment schedules. */
    @GetMapping("/execution-schedules")
    public ResponseEntity<List<ExecutionScheduleDTO>> consultExecutionSchedules(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @RequestParam(value = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(value = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(value = "modality", required = false) String modality,
            @RequestParam(value = "locationId", required = false) String locationId) {
        return ResponseEntity.ok(trackingService.consultExecutionSchedules(
                new ExecutionScheduleQueryDTO(from, to, modality, locationId), actorId, actorRole));
    }

    /** Step 3: one order with its history and appointment. */
    @GetMapping("/{orderId}")
    public ResponseEntity<OrderTrackingDTO> getOrder(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @PathVariable("orderId") String orderId) {
        return ResponseEntity.ok(trackingService.getOrderTracking(orderId, actorId, actorRole));
    }

    /** 3a: modify priority or clinical details of an order not yet executed. */
    @PatchMapping("/{orderId}")
    public ResponseEntity<OrderTrackingDTO> updateOrder(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @PathVariable("orderId") String orderId,
            @RequestBody UpdateOrderPayload payload) {
        return ResponseEntity.ok(trackingService.updatePendingOrder(new UpdateOrderRequestDTO(orderId,
                payload.expectedVersion() == null ? -1 : payload.expectedVersion(), payload.priority(),
                payload.clinicalIndication(), payload.clinicalJustification(), payload.reason(), actorId, actorRole)));
    }

    /** 3a: cancel an order not yet executed; releases its appointment. */
    @PostMapping("/{orderId}/cancel")
    public ResponseEntity<OrderTrackingDTO> cancelOrder(
            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole,
            @PathVariable("orderId") String orderId,
            @RequestBody CancelOrderPayload payload) {
        return ResponseEntity.ok(trackingService.cancelOrder(new CancelOrderRequestDTO(orderId,
                payload.expectedVersion() == null ? -1 : payload.expectedVersion(), payload.reason(),
                actorId, actorRole)));
    }

    /** Request body of PATCH; the actor comes from the headers. */
    public record UpdateOrderPayload(Long expectedVersion, PriorityLevel priority, String clinicalIndication,
                                     String clinicalJustification, String reason) {
    }

    /** Request body of the cancellation; the actor comes from the headers. */
    public record CancelOrderPayload(Long expectedVersion, String reason) {
    }
}
