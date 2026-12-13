package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.OrderTrackingDTO;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Views of UC-PHY-03 in the client app: the physician tracks and manages their orders and consults the execution
 * schedules.
 *
 * <p>Flow: {@code GET /orders/tracking} lists the orders with their status and filters (steps 1-3) →
 * {@code GET /orders/tracking/{orderId}} shows the history and the assigned appointment (step 3) and, while the
 * order is not executed, the forms of 3a ({@code POST .../modify} and {@code POST .../cancel}, both with a reason) →
 * {@code GET /orders/schedules} shows the availability of the examination rooms per day (steps 4-6). The actor comes
 * from the {@code X-Actor-Id}/{@code X-Actor-Role} headers until the client has login, as in the other views.
 */
@Controller
@RequestMapping("/orders")
public class OrderTrackingViewController {

    static final String LIST_VIEW = "orders/tracking-list";
    static final String DETAIL_VIEW = "orders/tracking-detail";
    static final String SCHEDULES_VIEW = "orders/schedules";

    private final OrderTrackingApiClient apiClient;

    public OrderTrackingViewController(OrderTrackingApiClient apiClient) {
        this.apiClient = apiClient;
    }

    /** Steps 1-3: the physician's orders, filtered by status, dates, patient, modality or priority. */
    @GetMapping("/tracking")
    public String list(@ModelAttribute("filter") OrderFilterForm filter, BindingResult binding, Model model,
                       @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                       @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        filterOptions(model);
        Map<String, String> errors = filter.validate();
        unknownValues(binding, errors);
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            model.addAttribute("orders", List.of());
            return LIST_VIEW;
        }
        try {
            model.addAttribute("orders", apiClient.listOrders(filter.toFilter(), actorId, actorRole));
        } catch (OrderTrackingClientException ex) {
            model.addAttribute("orders", List.of());
            model.addAttribute("failure", ex);
            if (ex.getKind() == OrderTrackingClientException.Kind.INVALID_DATA) {
                model.addAttribute("errors", serverFieldErrors(ex.getInvalidFields()));
            }
        }
        return LIST_VIEW;
    }

    /** Step 3: tracking history and assigned appointment of one order. */
    @GetMapping("/tracking/{orderId}")
    public String detail(@PathVariable("orderId") String orderId, Model model,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        model.addAttribute("priorities", PriorityLevel.values());
        load(orderId, model, actorId, actorRole);
        return DETAIL_VIEW;
    }

    /** 3a: modify the priority or the clinical details of a pending order. */
    @PostMapping("/tracking/{orderId}/modify")
    public String modify(@PathVariable("orderId") String orderId, @ModelAttribute("change") OrderChangeForm change,
                         Model model,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        model.addAttribute("priorities", PriorityLevel.values());
        model.addAttribute("action", "modify");
        OrderTrackingDTO current = current(orderId, model, actorId, actorRole);
        if (current == null) {
            return DETAIL_VIEW;
        }
        Map<String, String> errors = change.validateModification(current.order());
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            return DETAIL_VIEW;
        }
        try {
            OrderTrackingDTO updated = apiClient.updateOrder(orderId, change.toUpdatePayload(current.order()),
                    actorId, actorRole);
            show(model, updated);
            model.addAttribute("modified", true);
        } catch (OrderTrackingClientException ex) {
            failed(orderId, ex, model, actorId, actorRole);
        }
        return DETAIL_VIEW;
    }

    /** 3a: cancel a pending order with its rationale; admissions releases the appointment. */
    @PostMapping("/tracking/{orderId}/cancel")
    public String cancel(@PathVariable("orderId") String orderId, @ModelAttribute("change") OrderChangeForm change,
                         Model model,
                         @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                         @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        model.addAttribute("priorities", PriorityLevel.values());
        model.addAttribute("action", "cancel");
        Map<String, String> errors = change.validateCancellation();
        if (!errors.isEmpty()) {
            OrderTrackingDTO current = current(orderId, model, actorId, actorRole);
            if (current != null) {
                model.addAttribute("errors", errors);
            }
            return DETAIL_VIEW;
        }
        try {
            OrderTrackingDTO cancelled = apiClient.cancelOrder(orderId, change.toCancelPayload(), actorId, actorRole);
            show(model, cancelled);
            model.addAttribute("cancelled", true);
        } catch (OrderTrackingClientException ex) {
            failed(orderId, ex, model, actorId, actorRole);
        }
        return DETAIL_VIEW;
    }

    /** Steps 4-6: the schedule matrix, one block per day. */
    @GetMapping("/schedules")
    public String schedules(@ModelAttribute("query") ScheduleQueryForm query, Model model,
                            @RequestHeader(value = "X-Actor-Id", defaultValue = "") String actorId,
                            @RequestHeader(value = "X-Actor-Role", defaultValue = "") String actorRole) {
        model.addAttribute("modalities", ModalityType.values());
        query.applyDefaults(LocalDate.now());
        Map<String, String> errors = query.validate();
        if (!errors.isEmpty()) {
            model.addAttribute("errors", errors);
            model.addAttribute("days", Map.of());
            return SCHEDULES_VIEW;
        }
        try {
            List<ExecutionScheduleDTO> schedules = apiClient.listExecutionSchedules(query.toQuery(), actorId,
                    actorRole);
            model.addAttribute("days", schedules.stream().collect(Collectors.groupingBy(ExecutionScheduleDTO::date,
                    TreeMap::new, Collectors.toList())));
        } catch (OrderTrackingClientException ex) {
            model.addAttribute("days", Map.of());
            model.addAttribute("failure", ex);
        }
        return SCHEDULES_VIEW;
    }

    private void filterOptions(Model model) {
        model.addAttribute("statuses", OrderStatus.values());
        model.addAttribute("modalities", ModalityType.values());
        model.addAttribute("priorities", PriorityLevel.values());
    }

    /** Loads the order into the model; on failure the view shows the error. */
    /**
     * A status, modality or priority that is not one of the listed values (an old or hand-typed link) fails the
     * binding; it is shown next to its field instead of a 400 error page (#281).
     */
    static void unknownValues(BindingResult binding, Map<String, String> errors) {
        binding.getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), "Select one of the listed values."));
    }

    private void load(String orderId, Model model, String actorId, String actorRole) {
        current(orderId, model, actorId, actorRole);
        if (!model.containsAttribute("change") && model.getAttribute("tracking") instanceof OrderTrackingDTO t) {
            model.addAttribute("change", OrderChangeForm.of(t.order()));
        }
    }

    private OrderTrackingDTO current(String orderId, Model model, String actorId, String actorRole) {
        try {
            OrderTrackingDTO tracking = apiClient.getTracking(orderId, actorId, actorRole);
            model.addAttribute("tracking", tracking);
            return tracking;
        } catch (OrderTrackingClientException ex) {
            model.addAttribute("failure", ex);
            return null;
        }
    }

    private static void show(Model model, OrderTrackingDTO tracking) {
        model.addAttribute("tracking", tracking);
        model.addAttribute("change", OrderChangeForm.of(tracking.order()));
    }

    /**
     * After a refusal the page shows the order as it is now, so a stale or executed order is visible at once; for
     * other failures the physician's input is kept so the request can be sent again.
     */
    private void failed(String orderId, OrderTrackingClientException ex, Model model, String actorId,
                        String actorRole) {
        if (ex.getKind() == OrderTrackingClientException.Kind.INVALID_DATA) {
            model.addAttribute("errors", serverFieldErrors(ex.getInvalidFields()));
        }
        if (ex.needsReload() || !model.containsAttribute("tracking")) {
            try {
                OrderTrackingDTO now = apiClient.getTracking(orderId, actorId, actorRole);
                if (ex.needsReload()) {
                    show(model, now);
                } else {
                    model.addAttribute("tracking", now);
                }
            } catch (OrderTrackingClientException reload) {
                // keep whatever is already shown
            }
        }
        model.addAttribute("failure", ex);
    }

    private static Map<String, String> serverFieldErrors(List<String> fields) {
        Map<String, String> errors = new LinkedHashMap<>();
        fields.forEach(f -> errors.put(f, "This field is mandatory or not valid."));
        return errors;
    }
}
