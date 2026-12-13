package com.sescam.radiodiagnostics.server.patients;

import com.sescam.radiodiagnostics.common.patients.CreatePatientRequestDTO;
import com.sescam.radiodiagnostics.common.patients.DischargePatientRequestDTO;
import com.sescam.radiodiagnostics.common.patients.PatientDTO;
import com.sescam.radiodiagnostics.common.patients.PatientSearchCriteriaDTO;
import com.sescam.radiodiagnostics.common.patients.PatientService;
import com.sescam.radiodiagnostics.common.patients.PatientSummaryDTO;
import com.sescam.radiodiagnostics.common.patients.UpdatePatientRequestDTO;
import com.sescam.radiodiagnostics.common.security.StandardRoles;
import com.sescam.radiodiagnostics.security.service.RoleBasedAccessControlService;

import com.sescam.radiodiagnostics.security.internal.RoleRepository;
import com.sescam.radiodiagnostics.security.internal.User;
import com.sescam.radiodiagnostics.security.internal.UserRepository;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Gives every patient registered in C6 a {@code PATIENT} account in C1 (ADR-020), so the patient use cases
 * (UC-PAT-01 to UC-PAT-06) can check the patient's role against C1. An existing account is left as it is. Everything
 * else is passed to C6 unchanged.
 */
public class PatientAccountProvisioningService implements PatientService {

    private final PatientService delegate;
    private final UserRepository users;
    private final RoleRepository roles;

    public PatientAccountProvisioningService(PatientService delegate, UserRepository users, RoleRepository roles) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.users = Objects.requireNonNull(users, "users");
        this.roles = Objects.requireNonNull(roles, "roles");
    }

    @Override
    public PatientDTO registerPatient(CreatePatientRequestDTO request) {
        PatientDTO patient = delegate.registerPatient(request);
        if (users.findById(patient.id()).isEmpty()) {
            roles.findByName(StandardRoles.PATIENT).ifPresent(role ->
                    users.save(new User(patient.id(), RoleBasedAccessControlService.ACTIVE, Set.of(role))));
        }
        return patient;
    }

    @Override
    public PatientDTO getPatientById(String patientId, String actorId, String actorRole) {
        return delegate.getPatientById(patientId, actorId, actorRole);
    }

    @Override
    public PatientDTO getPatientByCip(String cip, String actorId, String actorRole) {
        return delegate.getPatientByCip(cip, actorId, actorRole);
    }

    @Override
    public List<PatientSummaryDTO> searchPatients(PatientSearchCriteriaDTO criteria, String actorId,
                                                  String actorRole) {
        return delegate.searchPatients(criteria, actorId, actorRole);
    }

    @Override
    public PatientDTO updatePatient(UpdatePatientRequestDTO request) {
        return delegate.updatePatient(request);
    }

    @Override
    public PatientDTO dischargePatient(DischargePatientRequestDTO request) {
        return delegate.dischargePatient(request);
    }
}
