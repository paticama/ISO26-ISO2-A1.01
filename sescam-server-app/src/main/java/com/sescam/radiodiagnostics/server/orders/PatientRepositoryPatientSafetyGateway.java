package com.sescam.radiodiagnostics.server.orders;

import com.sescam.radiodiagnostics.common.orders.ConstraintType;
import com.sescam.radiodiagnostics.common.orders.PatientSafetyGateway;
import com.sescam.radiodiagnostics.common.orders.SafetyConstraintDTO;
import com.sescam.radiodiagnostics.patients.domain.Patient;
import com.sescam.radiodiagnostics.patients.repository.PatientRepository;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Cross-module adapter implementing C4's {@link PatientSafetyGateway} from C6's {@link PatientRepository}
 * (ADR-003, ADR-014; Transition Audit Finding F2).
 *
 * <p>Until an external HL7/FHIR EHR connector (C9) is deployed, active clinical safety constraints are derived from
 * the patient's {@code clinicalSummaryNotes} registered in C6 (looked up by patient ID or CIP). Recognized clinical
 * indicators (English and Spanish, accent- and case-insensitive) map to {@link ConstraintType}:
 * <ul>
 *   <li>{@link ConstraintType#CONTRAST_ALLERGY}: contrast / iodine / gadolinium allergy
 *       (marked absolute when {@code anaphylaxis}, {@code severe}, {@code anafilaxia}, or {@code grave} is present);</li>
 *   <li>{@link ConstraintType#RENAL_IMPAIRMENT}: renal impairment, kidney disease, CKD, eGFR, insuficiencia renal;</li>
 *   <li>{@link ConstraintType#PREGNANCY}: pregnancy, pregnant, embarazo, embarazada;</li>
 *   <li>{@link ConstraintType#FERROMAGNETIC_IMPLANT}: pacemaker, ferromagnetic implant, metal implant, cochlear implant,
 *       marcapasos, implante ferromagnetico (always an absolute contraindication for MRI).</li>
 * </ul>
 */
public class PatientRepositoryPatientSafetyGateway implements PatientSafetyGateway {

    private final PatientRepository patientRepository;

    public PatientRepositoryPatientSafetyGateway(PatientRepository patientRepository) {
        this.patientRepository = Objects.requireNonNull(patientRepository, "patientRepository must not be null");
    }

    @Override
    public List<SafetyConstraintDTO> getActiveConstraints(String patientId) {
        if (patientId == null || patientId.isBlank()) {
            return List.of();
        }
        String key = patientId.trim();
        Optional<Patient> patient = patientRepository.findById(key)
                .or(() -> patientRepository.findByCip(key));
        if (patient.isEmpty()) {
            return List.of();
        }
        String notes = patient.get().getClinicalSummaryNotes();
        if (notes == null || notes.isBlank()) {
            return List.of();
        }
        return parseConstraints(patient.get().getId(), notes);
    }

    private static List<SafetyConstraintDTO> parseConstraints(String patientId, String rawNotes) {
        String normalized = normalize(rawNotes);
        List<SafetyConstraintDTO> constraints = new ArrayList<>();

        if (containsAny(normalized,
                "contrast allergy", "contrast_allergy", "iodine allergy", "gadolinium allergy",
                "allergy to contrast", "alergia al contraste", "alergia a contraste", "alergia contraste")) {
            boolean absolute = containsAny(normalized,
                    "anaphylaxis", "anafilaxia", "severe contrast", "alergia grave", "absolute contrast");
            constraints.add(new SafetyConstraintDTO(
                    "SAFE-" + patientId + "-CONTRAST_ALLERGY",
                    ConstraintType.CONTRAST_ALLERGY,
                    absolute,
                    "Contrast allergy documented in patient clinical notes: " + rawNotes
            ));
        }

        if (containsAny(normalized,
                "renal impairment", "renal_impairment", "kidney disease", "kidney failure",
                "ckd", "egfr", "insuficiencia renal", "enfermedad renal")) {
            constraints.add(new SafetyConstraintDTO(
                    "SAFE-" + patientId + "-RENAL_IMPAIRMENT",
                    ConstraintType.RENAL_IMPAIRMENT,
                    false,
                    "Renal impairment documented in patient clinical notes: " + rawNotes
            ));
        }

        if (containsAny(normalized,
                "pregnancy", "pregnant", "gestation", "embarazo", "embarazada", "gestacion")) {
            constraints.add(new SafetyConstraintDTO(
                    "SAFE-" + patientId + "-PREGNANCY",
                    ConstraintType.PREGNANCY,
                    false,
                    "Pregnancy documented in patient clinical notes: " + rawNotes
            ));
        }

        if (containsAny(normalized,
                "ferromagnetic", "ferromagnetic_implant", "pacemaker", "metal implant", "metallic implant",
                "cochlear implant", "aneurysm clip", "marcapasos", "implante ferromagnetico", "implante metalico")) {
            constraints.add(new SafetyConstraintDTO(
                    "SAFE-" + patientId + "-FERROMAGNETIC_IMPLANT",
                    ConstraintType.FERROMAGNETIC_IMPLANT,
                    true,
                    "Ferromagnetic implant documented in patient clinical notes: " + rawNotes
            ));
        }

        return List.copyOf(constraints);
    }

    private static String normalize(String text) {
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    private static boolean containsAny(String normalized, String... keywords) {
        for (String keyword : keywords) {
            if (normalized.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
