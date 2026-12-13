package com.sescam.radiodiagnostics.server.patients;

import com.sescam.radiodiagnostics.common.patients.CreatePatientRequestDTO;
import com.sescam.radiodiagnostics.common.patients.DischargePatientRequestDTO;
import com.sescam.radiodiagnostics.common.patients.PatientDTO;
import com.sescam.radiodiagnostics.common.patients.PatientSearchCriteriaDTO;
import com.sescam.radiodiagnostics.common.patients.PatientService;
import com.sescam.radiodiagnostics.common.patients.UpdatePatientRequestDTO;
import com.sescam.radiodiagnostics.security.internal.StandardRoleCatalog;

import com.sescam.radiodiagnostics.security.internal.InMemoryRoleRepository;
import com.sescam.radiodiagnostics.security.internal.InMemoryUserRepository;
import com.sescam.radiodiagnostics.security.internal.Role;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PatientAccountProvisioningServiceTest {

    private PatientService c6;
    private InMemoryUserRepository users;
    private PatientAccountProvisioningService service;

    @BeforeEach
    void setUp() {
        c6 = mock(PatientService.class);
        InMemoryRoleRepository roles = new InMemoryRoleRepository();
        StandardRoleCatalog.loadRoles(roles);
        users = new InMemoryUserRepository();
        StandardRoleCatalog.loadUsers("PAT-OLD:PATIENT|ADMISSIONS_STAFF", roles, users);
        service = new PatientAccountProvisioningService(c6, users, roles);
    }

    @Test
    @DisplayName("A registered patient gets an active PATIENT account")
    void createsPatientAccount() {
        CreatePatientRequestDTO request = mock(CreatePatientRequestDTO.class);
        PatientDTO patient = mock(PatientDTO.class);
        when(patient.id()).thenReturn("PAT-NEW");
        when(c6.registerPatient(request)).thenReturn(patient);

        assertThat(service.registerPatient(request)).isSameAs(patient);
        assertThat(users.findById("PAT-NEW")).hasValueSatisfying(user -> {
            assertThat(user.accountStatus()).isEqualTo("ACTIVE");
            assertThat(user.roles()).extracting(Role::name).containsExactly("PATIENT");
        });
    }

    @Test
    @DisplayName("An existing account keeps its roles")
    void keepsExistingAccount() {
        PatientDTO patient = mock(PatientDTO.class);
        when(patient.id()).thenReturn("PAT-OLD");
        when(c6.registerPatient(null)).thenReturn(patient);

        service.registerPatient(null);

        assertThat(users.findById("PAT-OLD").orElseThrow().roles()).hasSize(2);
    }

    @Test
    @DisplayName("Every other operation is passed to C6 unchanged")
    void delegates() {
        PatientSearchCriteriaDTO criteria = mock(PatientSearchCriteriaDTO.class);
        UpdatePatientRequestDTO update = mock(UpdatePatientRequestDTO.class);
        DischargePatientRequestDTO discharge = mock(DischargePatientRequestDTO.class);
        when(c6.searchPatients(criteria, "a", "r")).thenReturn(List.of());

        service.getPatientById("P", "a", "r");
        service.getPatientByCip("C", "a", "r");
        assertThat(service.searchPatients(criteria, "a", "r")).isEmpty();
        service.updatePatient(update);
        service.dischargePatient(discharge);

        verify(c6).getPatientById("P", "a", "r");
        verify(c6).getPatientByCip("C", "a", "r");
        verify(c6).updatePatient(update);
        verify(c6).dischargePatient(discharge);
    }
}
