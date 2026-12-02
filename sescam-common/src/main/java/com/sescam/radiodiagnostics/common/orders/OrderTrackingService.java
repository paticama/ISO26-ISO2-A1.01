package com.sescam.radiodiagnostics.common.orders;

import java.util.List;

/**
 * Public service contract of C4 (sescam-orders) realizing UC-PHY-03: Manage Orders and Consult Clinical Execution
 * Schedules. Every method checks that the actor may order procedures; a physician only sees and changes the orders
 * they prescribed. Access to orders and every change are audited (NFR-11, FR-ADM-13).
 */
public interface OrderTrackingService {

    /**
     * Steps 2-3: the actor's orders matching the filter, newest first.
     *
     * @throws UnauthorizedOrderAccessException if the actor may not order procedures
     * @throws InvalidOrderDataException        if {@code from} is after {@code to}
     */
    List<OrderResponseDTO> listMyOrders(OrderFilterDTO filter, String actorId, String actorRole);

    /**
     * Step 3: one order with its tracking history and assigned appointment.
     *
     * @throws OrderNotFoundException if it does not exist or belongs to another physician
     */
    OrderTrackingDTO getOrderTracking(String orderId, String actorId, String actorRole);

    /**
     * 3a: changes priority or clinical details of an order not yet executed.
     *
     * @throws InvalidOrderDataException       if nothing changes or the reason is missing
     * @throws OrderNotModifiableException     if the order was executed, reported or cancelled
     * @throws ConcurrentOrderChangeException  if the order changed since it was read
     */
    OrderTrackingDTO updatePendingOrder(UpdateOrderRequestDTO request);

    /**
     * 3a: cancels an order not yet executed with an explicit rationale; writes an immutable audit record and frees
     * its appointment slot in admissions.
     *
     * @throws InvalidOrderDataException       if the reason is missing
     * @throws OrderNotModifiableException     if the order was executed, reported or cancelled
     * @throws ConcurrentOrderChangeException  if the order changed since it was read
     * @throws AppointmentReleaseException     if admissions refuses to release the slot (nothing is cancelled)
     */
    OrderTrackingDTO cancelOrder(CancelOrderRequestDTO request);

    /**
     * Steps 4-5: availability of the room and equipment schedules (C3) in the date range, ordered by start.
     *
     * @throws InvalidOrderDataException if the range is missing, reversed or longer than
     *                                   {@link ExecutionScheduleQueryDTO#MAX_DAYS} days
     */
    List<ExecutionScheduleDTO> consultExecutionSchedules(ExecutionScheduleQueryDTO query, String actorId,
                                                         String actorRole);
}
