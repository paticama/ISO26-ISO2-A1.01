package com.sescam.radiodiagnostics.orders.domain;

import com.sescam.radiodiagnostics.common.orders.FollowUpOccurrenceDTO;
import com.sescam.radiodiagnostics.common.orders.FollowUpStatus;

import java.time.LocalDate;
import java.util.Objects;

/**
 * One follow-up of a {@link SurveillancePlan}: a future scheduling requirement queued for admissions.
 */
public class FollowUpOccurrence {

    private final int sequence;
    private final LocalDate dueDate;
    private FollowUpStatus status;

    public FollowUpOccurrence(int sequence, LocalDate dueDate) {
        if (sequence < 1) {
            throw new IllegalArgumentException("sequence must be at least 1");
        }
        this.sequence = sequence;
        this.dueDate = Objects.requireNonNull(dueDate, "dueDate");
        this.status = FollowUpStatus.QUEUED;
    }

    public FollowUpOccurrenceDTO toDTO() {
        return new FollowUpOccurrenceDTO(sequence, dueDate, status);
    }

    public int getSequence() {
        return sequence;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public FollowUpStatus getStatus() {
        return status;
    }
}
