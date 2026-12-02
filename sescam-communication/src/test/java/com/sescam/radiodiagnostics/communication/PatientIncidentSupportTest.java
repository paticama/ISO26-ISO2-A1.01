package com.sescam.radiodiagnostics.communication;

import com.sescam.radiodiagnostics.common.communication.LinkedItemType;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentCategory;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentDTO;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentReportedEvent;
import com.sescam.radiodiagnostics.common.communication.PatientIncidentStatus;
import com.sescam.radiodiagnostics.communication.domain.PatientIncident;
import com.sescam.radiodiagnostics.communication.internal.InMemoryPatientCareItemGateway;
import com.sescam.radiodiagnostics.communication.internal.NoOpPatientIncidentEventPublisher;
import com.sescam.radiodiagnostics.communication.repository.InMemoryPatientIncidentRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PatientIncidentSupportTest {

    private static final Instant T0 = Instant.parse("2026-12-02T10:00:00Z");

    private static PatientIncident incident(String id, String patient, Instant at) {
        return new PatientIncident(id, "INC-2026-" + id, patient, PatientIncidentCategory.FACILITIES,
                LocalDate.of(2026, 12, 1), "text", null, null, at);
    }

    @Test
    void entityStartsReceivedWithoutResponse() {
        PatientIncident i = incident("PIN-1", "PAT-1", T0);
        PatientIncidentDTO dto = i.toDTO();
        assertThat(i.getStatus()).isEqualTo(PatientIncidentStatus.RECEIVED);
        assertThat(dto.staffResponse()).isNull();
        assertThat(dto.submittedAt()).isEqualTo(T0);
        assertThat(dto.updatedAt()).isEqualTo(T0);
        assertThat(i.getTrackingNumber()).isEqualTo("INC-2026-PIN-1");
        assertThat(i.getPatientId()).isEqualTo("PAT-1");
    }

    @Test
    void repositoryRejectsDuplicateId() {
        InMemoryPatientIncidentRepository repo = new InMemoryPatientIncidentRepository();
        repo.save(incident("PIN-1", "PAT-1", T0));
        assertThatThrownBy(() -> repo.save(incident("PIN-1", "PAT-1", T0)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(repo.count()).isEqualTo(1);
    }

    @Test
    void repositoryOrdersMostRecentFirstPerPatient() {
        InMemoryPatientIncidentRepository repo = new InMemoryPatientIncidentRepository();
        repo.save(incident("PIN-1", "PAT-1", T0));
        repo.save(incident("PIN-2", "PAT-1", T0.plusSeconds(5)));
        repo.save(incident("PIN-3", "PAT-2", T0.plusSeconds(9)));
        assertThat(repo.findByPatientId("PAT-1")).extracting(PatientIncident::getIncidentId)
                .containsExactly("PIN-2", "PIN-1");
        assertThat(repo.findByPatientId("NONE")).isEmpty();
    }

    @Test
    void gatewayItemsPerPatientMostRecentFirst() {
        InMemoryPatientCareItemGateway gw = new InMemoryPatientCareItemGateway();
        assertThat(gw.listRecentItems("PAT-DEMO-2")).extracting("itemId").containsExactly("EXE-DEMO-CT", "BKG-DEMO-2");
        assertThat(gw.listRecentItems("PAT-X")).isEmpty();
        assertThat(gw.findPatientItem("PAT-DEMO-1", LinkedItemType.APPOINTMENT, "BKG-DEMO-1")).isPresent();
        assertThat(gw.findPatientItem("PAT-DEMO-1", LinkedItemType.PROCEDURE, "BKG-DEMO-1")).isEmpty();
        assertThat(gw.findPatientItem("PAT-DEMO-1", LinkedItemType.APPOINTMENT, "BKG-DEMO-2")).isEmpty();
    }

    @Test
    void noOpPublisherDoesNothing() {
        assertThatCode(() -> new NoOpPatientIncidentEventPublisher().publishIncidentReported(
                new PatientIncidentReportedEvent("PIN-1", "INC-1", "PAT-1", PatientIncidentCategory.FACILITIES,
                        null, null, T0))).doesNotThrowAnyException();
    }

    @Test
    void repositoryRejectsDuplicateTrackingNumberAndLeavesNoPartialEntry() {
        InMemoryPatientIncidentRepository repo = new InMemoryPatientIncidentRepository();
        repo.save(incident("PIN-1", "PAT-1", T0));
        PatientIncident clash = new PatientIncident("PIN-2", "INC-2026-PIN-1", "PAT-1",
                PatientIncidentCategory.FACILITIES, LocalDate.of(2026, 12, 1), "text", null, null, T0);

        assertThatThrownBy(() -> repo.save(clash)).isInstanceOf(IllegalStateException.class);

        assertThat(repo.count()).isEqualTo(1);
        assertThat(repo.findByPatientId("PAT-1")).extracting(PatientIncident::getIncidentId).containsExactly("PIN-1");
        assertThat(repo.existsByTrackingNumber("INC-2026-PIN-1")).isTrue();
        assertThat(repo.existsByTrackingNumber("INC-2026-PIN-2")).isFalse();
        // the id of the rejected incident is free again
        repo.save(incident("PIN-2", "PAT-1", T0));
        assertThat(repo.count()).isEqualTo(2);
    }
}
