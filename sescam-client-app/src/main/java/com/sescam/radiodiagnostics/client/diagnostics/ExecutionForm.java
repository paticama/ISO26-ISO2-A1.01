package com.sescam.radiodiagnostics.client.diagnostics;

import com.sescam.radiodiagnostics.common.diagnostics.IncidentDTO;
import com.sescam.radiodiagnostics.common.diagnostics.IncidentSeverity;
import com.sescam.radiodiagnostics.common.diagnostics.IncidentType;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Execution form of the UC-PHY-05 view. It checks what does not depend on the procedure (mandatory fields, times,
 * negative values, incident and abort data) before calling the server. The rules that depend on the procedure
 * (consent required, dose per modality) are checked by the server and come back as field errors.
 *
 * <p>One execution may have several incidents (2a, #188): each is a row of {@link #getIncidents()}, bound as
 * {@code incidents[i].type}, {@code .severity}, {@code .description} and {@code .treatment}. Rows left empty are
 * ignored.
 */
public class ExecutionForm {

    static final int MAX_TEXT_LENGTH = 2000;

    /** One incident row of the form. */
    public static class IncidentRow {
        private IncidentType type;
        private IncidentSeverity severity;
        private String description;
        private String treatment;

        public IncidentRow() {
        }

        public IncidentRow(IncidentType type, IncidentSeverity severity, String description, String treatment) {
            this.type = type;
            this.severity = severity;
            this.description = description;
            this.treatment = treatment;
        }

        /** True when no field of the row was filled in. */
        public boolean isEmpty() {
            return type == null && severity == null && isBlank(description) && isBlank(treatment);
        }

        public IncidentType getType() {
            return type;
        }

        public void setType(IncidentType type) {
            this.type = type;
        }

        public IncidentSeverity getSeverity() {
            return severity;
        }

        public void setSeverity(IncidentSeverity severity) {
            this.severity = severity;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getTreatment() {
            return treatment;
        }

        public void setTreatment(String treatment) {
            this.treatment = treatment;
        }
    }

    private String orderId;
    private LocalDateTime startedAt;
    private LocalDateTime endedAt;
    private String roomEquipmentId;
    private String contrastBatch;
    private Double contrastVolumeMl;
    private Double doseDlp;
    private Double doseCtdiVol;
    private Double radiotracerActivityMBq;
    private boolean informedConsentVerified;
    private List<IncidentRow> incidents = new ArrayList<>();
    private boolean aborted;
    private String abortReason;

    /** Field name → error message; empty when the form is valid. */
    public Map<String, String> validate() {
        Map<String, String> errors = new LinkedHashMap<>();
        if (isBlank(orderId)) {
            errors.put("orderId", "Select the procedure.");
        }
        if (startedAt == null) {
            errors.put("startedAt", "Enter the actual start.");
        }
        if (endedAt == null) {
            errors.put("endedAt", "Enter the actual end.");
        } else if (startedAt != null && endedAt.isBefore(startedAt)) {
            errors.put("endedAt", "The end must be after the start.");
        }
        if (isBlank(roomEquipmentId)) {
            errors.put("roomEquipmentId", "Enter the room or equipment used.");
        }
        notNegative(errors, "contrastVolumeMl", contrastVolumeMl);
        notNegative(errors, "doseDlp", doseDlp);
        notNegative(errors, "doseCtdiVol", doseCtdiVol);
        notNegative(errors, "radiotracerActivityMBq", radiotracerActivityMBq);
        if (contrastVolumeMl != null && contrastVolumeMl > 0 && isBlank(contrastBatch)) {
            errors.put("contrastBatch", "Enter the batch of the contrast administered.");
        }
        for (int i = 0; i < incidents.size(); i++) {
            IncidentRow row = incidents.get(i);
            if (row != null && !row.isEmpty()) {
                validateIncident(errors, "incidents[" + i + "].", row);
            }
        }
        if (aborted && !hasIncident()) {
            validateIncident(errors, "incidents[0].", new IncidentRow());
        }
        if (aborted && isBlank(abortReason)) {
            errors.put("abortReason", "Give the reason the procedure was aborted.");
        }
        return errors;
    }

    private static void validateIncident(Map<String, String> errors, String prefix, IncidentRow row) {
        if (row.type == null) {
            errors.put(prefix + "type", "Select the incident type.");
        }
        if (row.severity == null) {
            errors.put(prefix + "severity", "Select the severity.");
        }
        if (isBlank(row.description)) {
            errors.put(prefix + "description", "Describe the incident.");
        } else if (row.description.trim().length() > MAX_TEXT_LENGTH) {
            errors.put(prefix + "description", "Use at most " + MAX_TEXT_LENGTH + " characters.");
        }
    }

    /** True when at least one incident row was filled in (2a). */
    public boolean hasIncident() {
        return incidents.stream().anyMatch(row -> row != null && !row.isEmpty());
    }

    /** Drops the rows left empty, so the row numbers match the incidents sent to the server. */
    public void removeEmptyIncidents() {
        incidents.removeIf(row -> row == null || row.isEmpty());
    }

    /** Adds an empty row ("Add another incident"). */
    public void addIncidentRow() {
        incidents.add(new IncidentRow());
    }

    /** Payload for the server, with local times read in {@code zone}. Call only on a valid form. */
    public ExecutionApiClient.ExecutionPayload toPayload(ZoneId zone) {
        List<IncidentDTO> payloadIncidents = incidents.stream()
                .filter(row -> row != null && !row.isEmpty())
                .map(row -> new IncidentDTO(row.type, row.severity, row.description.trim(),
                        blankToNull(row.treatment), null))
                .toList();
        return new ExecutionApiClient.ExecutionPayload(orderId.trim(), startedAt.atZone(zone).toInstant(),
                endedAt.atZone(zone).toInstant(), roomEquipmentId.trim(), blankToNull(contrastBatch),
                contrastVolumeMl, doseDlp, doseCtdiVol, radiotracerActivityMBq, informedConsentVerified, aborted,
                aborted ? abortReason.trim() : null, payloadIncidents);
    }

    public List<IncidentRow> getIncidents() {
        return incidents;
    }

    public void setIncidents(List<IncidentRow> incidents) {
        this.incidents = incidents == null ? new ArrayList<>() : new ArrayList<>(incidents);
    }

    private static void notNegative(Map<String, String> errors, String field, Double value) {
        if (value != null && value < 0) {
            errors.put(field, "The value cannot be negative.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String blankToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getEndedAt() {
        return endedAt;
    }

    public void setEndedAt(LocalDateTime endedAt) {
        this.endedAt = endedAt;
    }

    public String getRoomEquipmentId() {
        return roomEquipmentId;
    }

    public void setRoomEquipmentId(String roomEquipmentId) {
        this.roomEquipmentId = roomEquipmentId;
    }

    public String getContrastBatch() {
        return contrastBatch;
    }

    public void setContrastBatch(String contrastBatch) {
        this.contrastBatch = contrastBatch;
    }

    public Double getContrastVolumeMl() {
        return contrastVolumeMl;
    }

    public void setContrastVolumeMl(Double contrastVolumeMl) {
        this.contrastVolumeMl = contrastVolumeMl;
    }

    public Double getDoseDlp() {
        return doseDlp;
    }

    public void setDoseDlp(Double doseDlp) {
        this.doseDlp = doseDlp;
    }

    public Double getDoseCtdiVol() {
        return doseCtdiVol;
    }

    public void setDoseCtdiVol(Double doseCtdiVol) {
        this.doseCtdiVol = doseCtdiVol;
    }

    public Double getRadiotracerActivityMBq() {
        return radiotracerActivityMBq;
    }

    public void setRadiotracerActivityMBq(Double radiotracerActivityMBq) {
        this.radiotracerActivityMBq = radiotracerActivityMBq;
    }

    public boolean isInformedConsentVerified() {
        return informedConsentVerified;
    }

    public void setInformedConsentVerified(boolean informedConsentVerified) {
        this.informedConsentVerified = informedConsentVerified;
    }

    public boolean isAborted() {
        return aborted;
    }

    public void setAborted(boolean aborted) {
        this.aborted = aborted;
    }

    public String getAbortReason() {
        return abortReason;
    }

    public void setAbortReason(String abortReason) {
        this.abortReason = abortReason;
    }
}
