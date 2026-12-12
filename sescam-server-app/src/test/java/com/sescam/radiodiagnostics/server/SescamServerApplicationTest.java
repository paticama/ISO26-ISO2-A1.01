package com.sescam.radiodiagnostics.server;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import com.sescam.radiodiagnostics.common.security.api.RoleAdministrationService;
import com.sescam.radiodiagnostics.common.security.api.AuditService;
import com.sescam.radiodiagnostics.server.security.RoleAdministrationController;

@SpringBootTest
@AutoConfigureMockMvc
class SescamServerApplicationTest {

    @Autowired
    private RoleAdministrationService roleAdministrationService;

    @Autowired
    private AuditService auditService;

    @Autowired
    private RoleAdministrationController controller;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void contextWiresTheSecurityModuleBehindItsInterfaces() {
        assertThat(roleAdministrationService).isNotNull();
        assertThat(auditService).isNotNull();
        assertThat(controller).isNotNull();
    }

    @Test
    void roleAdministrationEndpointIsMappedAndReturnsSeededRoles() throws Exception {
        mockMvc.perform(get("/api/security/users/dr-1/roles").param("administratorId", "admin-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("dr-1"))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.roles[0].name").value("PHYSICIAN"));
    }
}
