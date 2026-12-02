package com.sescam.radiodiagnostics.client.orders;

import com.sescam.radiodiagnostics.common.orders.SafetyConstraintDTO;

import java.util.List;

/**
 * Error returned by the UC-PHY-02 server API, translated for the view (3a, safety alert, 400, 403, 404).
 */
public class SurveillanceClientException extends RuntimeException {

    public enum Kind { FORBIDDEN, INVALID_DATA, NOT_FOUND, INELIGIBLE_EXAM, SAFETY_ALERT, FAILED, SERVER_UNREACHABLE }

    private final Kind kind;
    private final List<SafetyConstraintDTO> constraints;
    private final List<String> invalidFields;

    public SurveillanceClientException(Kind kind, String message, Throwable cause) {
        this(kind, message, List.of(), List.of(), cause);
    }

    public SurveillanceClientException(Kind kind, String message, List<SafetyConstraintDTO> constraints,
                                       List<String> invalidFields, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.constraints = List.copyOf(constraints);
        this.invalidFields = List.copyOf(invalidFields);
    }

    public Kind getKind() {
        return kind;
    }

    /** Safety alert: the incompatible constraints; empty for any other kind. */
    public List<SafetyConstraintDTO> getConstraints() {
        return constraints;
    }

    /** Fields the server rejected; empty for any other kind. */
    public List<String> getInvalidFields() {
        return invalidFields;
    }

    public boolean isSafetyAlert() {
        return kind == Kind.SAFETY_ALERT;
    }

    /** 3a: the examination cannot recur; the view offers a single order (UC-PHY-01) instead. */
    public boolean isIneligibleExam() {
        return kind == Kind.INELIGIBLE_EXAM;
    }

    /** True when the physician can simply send the plan again. */
    public boolean canRetry() {
        return kind == Kind.FAILED || kind == Kind.SERVER_UNREACHABLE;
    }
}
