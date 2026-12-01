package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.ScheduledReminder;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryScheduledReminderRepository implements ScheduledReminderRepository {

    private final Map<String, ScheduledReminder> store = new ConcurrentHashMap<>();

    @Override
    public ScheduledReminder save(ScheduledReminder reminder) {
        store.put(reminder.getReminderId(), reminder);
        return reminder;
    }

    @Override
    public Optional<ScheduledReminder> findActiveByBookingId(String bookingId) {
        return store.values().stream()
                .filter(r -> r.isActive() && r.getBookingId().equals(bookingId))
                .findFirst();
    }

    @Override
    public List<ScheduledReminder> findAllActive() {
        return store.values().stream()
                .filter(ScheduledReminder::isActive)
                .toList();
    }
}
