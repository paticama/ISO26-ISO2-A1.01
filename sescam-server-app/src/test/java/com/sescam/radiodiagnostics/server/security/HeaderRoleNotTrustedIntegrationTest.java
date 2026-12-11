package com.sescam.radiodiagnostics.server.security;

import com.sescam.radiodiagnostics.common.patients.AddressDTO;
import com.sescam.radiodiagnostics.common.patients.CreatePatientRequestDTO;
import com.sescam.radiodiagnostics.common.patients.Gender;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.common.patients.PatientDTO;
import com.sescam.radiodiagnostics.common.patients.PatientService;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * #181: the server no longer trusts the role sent in {@code X-Actor-Role}. C1 decides with the roles it stores
 * (ADR-020).
 */
@SpringBootTest
@AutoConfigureMockMvc
class HeaderRoleNotTrustedIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessControlService accessControl;

    @Autowired
    private PatientService patientService;

    @Test
    @DisplayName("An administrator stored in C1 may read the configuration")
    void storedAdministratorIsAllowed() throws Exception {
        mockMvc.perform(get("/api/v1/configurations")
                        .header("X-Actor-Id", "admin-1").header("X-Actor-Role", "ADMINISTRATOR"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("A physician who claims ADMINISTRATOR in the header is refused")
    void claimedRoleNotHeldIsRefused() throws Exception {
        mockMvc.perform(get("/api/v1/configurations")
                        .header("X-Actor-Id", "phy-1").header("X-Actor-Role", "ADMINISTRATOR"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("An actor unknown to C1 is refused whatever role it claims")
    void unknownActorIsRefused() throws Exception {
        mockMvc.perform(get("/api/v1/configurations")
                        .header("X-Actor-Id", "intruder").header("X-Actor-Role", "SYSTEM_ADMINISTRATOR"))
                .andExpect(status().isForbidden());
        assertThat(accessControl.canOrderProcedures("intruder", "PHYSICIAN")).isFalse();
    }

    @Test
    @DisplayName("The server's own service accounts exist in C1")
    void serviceAccountsExist() {
        assertThat(accessControl.canManagePatients("admissions-system", "ADMISSIONS_STAFF")).isTrue();
        assertThat(accessControl.canManageConfiguration("communication-system", "ADMINISTRATOR")).isTrue();
        assertThat(accessControl.canOrderProcedures("orders-system", "PHYSICIAN")).isFalse();
    }

    @Test
    @DisplayName("A newly registered patient gets a PATIENT account in C1, and only that role")
    void registeredPatientGetsPatientAccount() {
        PatientDTO patient = patientService.registerPatient(new CreatePatientRequestDTO(
                "CIP-RBAC-001", "11223344B", "Lucia", "Moreno", LocalDate.of(1990, 1, 1),
                Gender.FEMALE, "600000000", "lucia@example.com",
                new AddressDTO("Calle Mayor 2", "Ciudad Real", "13001", "Ciudad Real"),
                PreferredNotificationChannel.EMAIL, null, null, "adm-1", "ADMISSIONS_STAFF"));

        assertThat(accessControl.canManageOwnAppointments(patient.id(), "PATIENT")).isTrue();
        assertThat(accessControl.canOrderProcedures(patient.id(), "PHYSICIAN")).isFalse();
    }
}
