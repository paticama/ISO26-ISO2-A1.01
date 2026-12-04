package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.catalogue.ModalityType;
import com.sescam.radiodiagnostics.common.orders.OrderFilterDTO;
import com.sescam.radiodiagnostics.common.orders.OrderStatus;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Filters of the order tracking view (UC-PHY-03, step 3). Dates arrive as text so that a wrong date is shown next
 * to its field instead of failing the whole request.
 */
public class OrderFilterForm {

    private OrderStatus status;
    private String from;
    private String to;
    private String patientId;
    private ModalityType modality;
    private PriorityLevel priority;

    /** Field name → error message; empty when the filters are valid. */
    public Map<String, String> validate() {
        Map<String, String> errors = new LinkedHashMap<>();
        LocalDate start = parse(from, "from", errors);
        LocalDate end = parse(to, "to", errors);
        if (start != null && end != null && start.isAfter(end)) {
            errors.put("to", "The end date must not be before the start date.");
        }
        return errors;
    }

    /** Filter for the server. Call only on valid filters. */
    public OrderFilterDTO toFilter() {
        return new OrderFilterDTO(status, date(from), date(to), isBlank(patientId) ? null : patientId.trim(),
                modality, priority);
    }

    static LocalDate parse(String value, String field, Map<String, String> errors) {
        if (isBlank(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            errors.put(field, "Use the date format yyyy-mm-dd.");
            return null;
        }
    }

    private static LocalDate date(String value) {
        return isBlank(value) ? null : LocalDate.parse(value.trim());
    }

    static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getTo() {
        return to;
    }

    public void setTo(String to) {
        this.to = to;
    }

    public String getPatientId() {
        return patientId;
    }

    public void setPatientId(String patientId) {
        this.patientId = patientId;
    }

    public ModalityType getModality() {
        return modality;
    }

    public void setModality(ModalityType modality) {
        this.modality = modality;
    }

    public PriorityLevel getPriority() {
        return priority;
    }

    public void setPriority(PriorityLevel priority) {
        this.priority = priority;
    }
}
