package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.orders.ConstraintType;
import com.sescam.radiodiagnostics.common.orders.CreateOrderDTO;
import com.sescam.radiodiagnostics.common.orders.OrderResponseDTO;
import com.sescam.radiodiagnostics.common.orders.OrderService;
import com.sescam.radiodiagnostics.common.orders.PriorityLevel;
import com.sescam.radiodiagnostics.common.orders.SafetyAlertException;
import com.sescam.radiodiagnostics.common.orders.SafetyConstraintDTO;
import com.sescam.radiodiagnostics.common.patients.CreatePatientRequestDTO;
import com.sescam.radiodiagnostics.common.patients.Gender;
import com.sescam.radiodiagnostics.common.patients.PatientDTO;
import com.sescam.radiodiagnostics.common.patients.PatientService;
import com.sescam.radiodiagnostics.common.patients.PatientStatus;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.patients.domain.Patient;
import com.sescam.radiodiagnostics.patients.repository.InMemoryPatientRepository;
import com.sescam.radiodiagnostics.patients.repository.PatientRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit and integration tests for {@link PatientRepositoryPatientSafetyGateway} (Transition Audit F2).
 */
class PatientRepositoryPatientSafetyGatewayTest {

    @Nested
    @DisplayName("Unit tests")
    class UnitTests {

        private final PatientRepository repository = new InMemoryPatientRepository();
        private final PatientRepositoryPatientSafetyGateway gateway =
                new PatientRepositoryPatientSafetyGateway(repository);

        private Patient savePatient(String id, String cip, String clinicalNotes) {
            Instant now = Instant.now();
            Patient p = new Patient(
                    id, cip, "12345678Z", "Ana", "Lopez", LocalDate.of(1985, 4, 12),
                    Gender.FEMALE, "600111222", "ana@sescam.es", null,
                    PreferredNotificationChannel.EMAIL, null, clinicalNotes,
                    PatientStatus.ACTIVE, 1L, now, now, "NOT_SYNCED", null);
            return repository.save(p);
        }

        @Test
        void returnsEmptyForNullBlankOrUnknownPatient() {
            assertThat(gateway.getActiveConstraints(null)).isEmpty();
            assertThat(gateway.getActiveConstraints("   ")).isEmpty();
            assertThat(gateway.getActiveConstraints("PAT-UNKNOWN")).isEmpty();
        }

        @Test
        void returnsEmptyWhenClinicalNotesAreBlankOrUnrelated() {
            savePatient("PAT-1", "CIP001", "");
            savePatient("PAT-2", "CIP002", "Hypertension controlled with medication");

            assertThat(gateway.getActiveConstraints("PAT-1")).isEmpty();
            assertThat(gateway.getActiveConstraints("PAT-2")).isEmpty();
        }

        @Test
        void parsesAllFourConstraintTypesAndResolvesByIdOrCip() {
            savePatient("PAT-3", "CIP003",
                    "Contrast allergy, renal impairment (CKD stage 3), pregnancy, and pacemaker");

            List<SafetyConstraintDTO> byId = gateway.getActiveConstraints("PAT-3");
            List<SafetyConstraintDTO> byCip = gateway.getActiveConstraints("CIP003");

            assertThat(byId).hasSize(4);
            assertThat(byCip).isEqualTo(byId);
            assertThat(byId).extracting(SafetyConstraintDTO::type).containsExactly(
                    ConstraintType.CONTRAST_ALLERGY,
                    ConstraintType.RENAL_IMPAIRMENT,
                    ConstraintType.PREGNANCY,
                    ConstraintType.FERROMAGNETIC_IMPLANT
            );
            assertThat(byId.get(0).absoluteContraindication()).isFalse();
            assertThat(byId.get(3).absoluteContraindication()).isTrue();
        }

        @Test
        void marksSevereContrastAllergyAsAbsoluteAndSupportsSpanishAccentedNotes() {
            savePatient("PAT-4", "CIP004",
                    "Alergia al contraste con anafilaxia previa; insuficiencia renal; embarazo; implante ferromagnético");

            List<SafetyConstraintDTO> constraints = gateway.getActiveConstraints("PAT-4");

            assertThat(constraints).hasSize(4);
            assertThat(constraints.get(0).type()).isEqualTo(ConstraintType.CONTRAST_ALLERGY);
            assertThat(constraints.get(0).absoluteContraindication()).isTrue();
            assertThat(constraints.get(3).type()).isEqualTo(ConstraintType.FERROMAGNETIC_IMPLANT);
            assertThat(constraints.get(3).absoluteContraindication()).isTrue();
        }
    }

    @Nested
    @SpringBootTest
    @DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
    @DisplayName("Spring integration tests (C6 -> C4 safety enforcement)")
    class IntegrationTests {

        @Autowired
        private PatientService patientService;

        @Autowired
        private OrderService orderService;

        private PatientDTO registerPatient(String cip, String dni, String clinicalNotes) {
            return patientService.registerPatient(new CreatePatientRequestDTO(
                    cip, dni, "Carlos", "Ruiz", LocalDate.of(1980, 6, 15),
                    Gender.MALE, "600222333", "carlos@sescam.es", null,
                    PreferredNotificationChannel.EMAIL, null, clinicalNotes,
                    "adm-1", "ADMISSIONS_STAFF"
            ));
        }

        @Test
        void blocksContrastExamOrderWhenPatientHasContrastAllergyAndAllowsOverride() {
            PatientDTO patient = registerPatient("CIP-SAFE-1", "11111111H", "Contrast allergy (mild rash)");

            CreateOrderDTO initialOrder = new CreateOrderDTO(
                    patient.id(), "CT-ABD-C", "Abdominal pain", "Rule out appendicitis",
                    PriorityLevel.ROUTINE, null, List.of(), "phy-1", "PHYSICIAN");

            assertThatThrownBy(() -> orderService.createOrder(initialOrder))
                    .isInstanceOf(SafetyAlertException.class)
                    .satisfies(ex -> {
                        SafetyAlertException alert = (SafetyAlertException) ex;
                        assertThat(alert.getConstraints())
                                .extracting(SafetyConstraintDTO::type)
                                .containsExactly(ConstraintType.CONTRAST_ALLERGY);
                    });

            String constraintId = "SAFE-" + patient.id() + "-CONTRAST_ALLERGY";
            CreateOrderDTO overriddenOrder = new CreateOrderDTO(
                    patient.id(), "CT-ABD-C", "Abdominal pain", "Rule out appendicitis",
                    PriorityLevel.ROUTINE, "Premedication protocol applied per radiology guidelines",
                    List.of(constraintId), "phy-1", "PHYSICIAN");

            OrderResponseDTO created = orderService.createOrder(overriddenOrder);
            assertThat(created.orderId()).isNotBlank();
            assertThat(created.overrideApproved()).isTrue();
            assertThat(created.overrideJustification()).isNotBlank();
        }

        @Test
        void blocksMriOrderWhenPatientHasPacemakerAndAllowsUltrasound() {
            PatientDTO patient = registerPatient("CIP-SAFE-2", "22222222J", "Cardiac pacemaker implanted 2022");

            CreateOrderDTO mriOrder = new CreateOrderDTO(
                    patient.id(), "MR-BRAIN", "Headache", "Persistent migraine",
                    PriorityLevel.ROUTINE, null, List.of(), "phy-1", "PHYSICIAN");

            assertThatThrownBy(() -> orderService.createOrder(mriOrder))
                    .isInstanceOf(SafetyAlertException.class)
                    .satisfies(ex -> {
                        SafetyAlertException alert = (SafetyAlertException) ex;
                        assertThat(alert.getConstraints())
                                .extracting(SafetyConstraintDTO::type)
                                .containsExactly(ConstraintType.FERROMAGNETIC_IMPLANT);
                        assertThat(alert.getConstraints().get(0).absoluteContraindication()).isTrue();
                    });

            CreateOrderDTO ultrasoundOrder = new CreateOrderDTO(
                    patient.id(), "US-ABD", "Routine check", "Abdominal screening",
                    PriorityLevel.ROUTINE, null, List.of(), "phy-1", "PHYSICIAN");
            OrderResponseDTO created = orderService.createOrder(ultrasoundOrder);
            assertThat(created.orderId()).isNotBlank();
        }
    }
}
