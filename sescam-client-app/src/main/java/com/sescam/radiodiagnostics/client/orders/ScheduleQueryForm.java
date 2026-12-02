package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.orders.ExecutionScheduleQueryDTO;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Query of the execution schedule view (UC-PHY-03, step 4): a range of at most
 * {@link ExecutionScheduleQueryDTO#MAX_DAYS} days, optionally one modality and one location. With no dates it shows
 * the next seven days.
 */
public class ScheduleQueryForm {

    static final int DEFAULT_DAYS = 7;

    private String from;
    private String to;
    private String modality;
    private String locationId;

    /** Fills the empty dates: from today, and one week from the start. */
    public void applyDefaults(LocalDate today) {
        if (OrderFilterForm.isBlank(from)) {
            from = today.toString();
        }
        if (OrderFilterForm.isBlank(to)) {
            LocalDate start = OrderFilterForm.parse(from, "from", new LinkedHashMap<>());
            to = (start == null ? today : start).plusDays(DEFAULT_DAYS - 1L).toString();
        }
    }

    /** Field name → error message; empty when the query is valid. */
    public Map<String, String> validate() {
        Map<String, String> errors = new LinkedHashMap<>();
        LocalDate start = OrderFilterForm.parse(from, "from", errors);
        LocalDate end = OrderFilterForm.parse(to, "to", errors);
        if (start != null && end != null) {
            if (start.isAfter(end)) {
                errors.put("to", "The end date must not be before the start date.");
            } else if (ChronoUnit.DAYS.between(start, end) >= ExecutionScheduleQueryDTO.MAX_DAYS) {
                errors.put("to", "Consult at most " + ExecutionScheduleQueryDTO.MAX_DAYS + " days at a time.");
            }
        }
        return errors;
    }

    /** Query for the server. Call only on a valid form with its defaults applied. */
    public ExecutionScheduleQueryDTO toQuery() {
        return new ExecutionScheduleQueryDTO(LocalDate.parse(from.trim()), LocalDate.parse(to.trim()),
                OrderFilterForm.isBlank(modality) ? null : modality.trim(),
                OrderFilterForm.isBlank(locationId) ? null : locationId.trim());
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

    public String getModality() {
        return modality;
    }

    public void setModality(String modality) {
        this.modality = modality;
    }

    public String getLocationId() {
        return locationId;
    }

    public void setLocationId(String locationId) {
        this.locationId = locationId;
    }
}
