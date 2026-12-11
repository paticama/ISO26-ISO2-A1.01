package com.sescam.radiodiagnostics.common.communication;

import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PatientIncidentContractsTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 27);

    private static SubmitIncidentDTO request(LinkedItemType type, String itemId) {
        return new SubmitIncidentDTO(PatientIncidentCategory.WAITING_TIME, DAY, "Waited two hours", type, itemId,
                false, "PAT-1", "PATIENT");
    }

    @Test
    @DisplayName("canReportOwnIncidents: only patients, exact role name, actor required")
    void canReportOwnIncidentsDefault() {
        AccessControlService ac = AccessControlService.standardRolesOnly();

        assertThat(ac.canReportOwnIncidents("PAT-1", "PATIENT")).isTrue();
        assertThat(ac.canReportOwnIncidents("PAT-1", " patient ")).isTrue();
        assertThat(ac.canReportOwnIncidents("adm-1", "ADMISSIONS_STAFF")).isFalse();
        assertThat(ac.canReportOwnIncidents("dr-1", "PHYSICIAN")).isFalse();
        assertThat(ac.canReportOwnIncidents("x", "NOT_A_PATIENT")).isFalse();
        assertThat(ac.canReportOwnIncidents(null, "PATIENT")).isFalse();
        assertThat(ac.canReportOwnIncidents(" ", "PATIENT")).isFalse();
        assertThat(ac.canReportOwnIncidents("PAT-1", null)).isFalse();
        assertThat(ac.canReportOwnIncidents("PAT-1", " ")).isFalse();
    }

    @Test
    @DisplayName("A report has a linked item when its type or its id is given")
    void hasLinkedItem() {
        assertThat(request(null, null).hasLinkedItem()).isFalse();
        assertThat(request(null, " ").hasLinkedItem()).isFalse();
        assertThat(request(LinkedItemType.APPOINTMENT, "BKG-1").hasLinkedItem()).isTrue();
        assertThat(request(LinkedItemType.PROCEDURE, null).hasLinkedItem()).isTrue();
        assertThat(request(null, "EXE-1").hasLinkedItem()).isTrue();
        assertThat(SubmitIncidentDTO.MAX_DESCRIPTION_LENGTH).isEqualTo(2000);
    }

    @Test
    @DisplayName("Form data reads null lists as empty and copies them")
    void formDataLists() {
        IncidentFormDataDTO empty = new IncidentFormDataDTO(null, null);
        assertThat(empty.categories()).isEmpty();
        assertThat(empty.recentItems()).isEmpty();

        List<LinkableItemDTO> items = new ArrayList<>(List.of(
                new LinkableItemDTO(LinkedItemType.APPOINTMENT, "BKG-1", DAY, "Chest X-ray")));
        IncidentFormDataDTO data = new IncidentFormDataDTO(List.of(PatientIncidentCategory.values()), items);
        items.clear();
        assertThat(data.recentItems()).hasSize(1);
        assertThat(data.categories()).contains(PatientIncidentCategory.CLINICAL_CONCERN);
        assertThatThrownBy(() -> data.recentItems().add(null)).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    @DisplayName("Only a clinical concern is flagged for the physician")
    void clinicalConcernEvent() {
        Instant now = Instant.parse("2026-11-27T10:00:00Z");
        assertThat(new PatientIncidentReportedEvent("I", "INC-1", "PAT-1", PatientIncidentCategory.CLINICAL_CONCERN,
                null, null, now).isClinicalConcern()).isTrue();
        assertThat(new PatientIncidentReportedEvent("I", "INC-1", "PAT-1", PatientIncidentCategory.FACILITIES,
                null, null, now).isClinicalConcern()).isFalse();
    }

    @Test
    @DisplayName("Exceptions: invalid fields are copied; a not-owned item is an access refusal (A3)")
    void exceptions() {
        List<String> fields = new ArrayList<>(List.of("description"));
        InvalidIncidentDataException invalid = new InvalidIncidentDataException("bad", fields);
        fields.clear();
        assertThat(invalid.getInvalidFields()).containsExactly("description");
        assertThat(invalid).hasMessage("bad");

        assertThat(new LinkedItemNotOwnedException("not yours"))
                .isInstanceOf(UnauthorizedIncidentAccessException.class)
                .hasMessage("not yours");
    }
}
