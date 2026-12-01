package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.ScheduledReminder;

import java.util.List;
import java.util.Optional;

public interface ScheduledReminderRepository {

    ScheduledReminder save(ScheduledReminder reminder);

    Optional<ScheduledReminder> findActiveByBookingId(String bookingId);

    List<ScheduledReminder> findAllActive();
}
