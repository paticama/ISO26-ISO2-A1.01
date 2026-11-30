package com.sescam.radiodiagnostics.admissions.repository;

import com.sescam.radiodiagnostics.admissions.domain.WorklistItem;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryWorklistRepository implements WorklistRepository {

    private final Map<String, WorklistItem> byBookingId = new ConcurrentHashMap<>();

    @Override
    public synchronized WorklistItem save(WorklistItem item) {
        byBookingId.put(item.getBookingId(), item);
        return item;
    }

    @Override
    public Optional<WorklistItem> findByBookingId(String bookingId) {
        return Optional.ofNullable(byBookingId.get(bookingId));
    }

    @Override
    public synchronized void remove(String bookingId) {
        byBookingId.remove(bookingId);
    }

    @Override
    public List<WorklistItem> findByDate(LocalDate date) {
        return byBookingId.values().stream()
                .filter(item -> item.getScheduledStart().toLocalDate().equals(date))
                .filter(WorklistItem::isActive)
                .sorted(Comparator.comparing(WorklistItem::getScheduledStart)
                        .thenComparing(WorklistItem::getResourceId)
                        .thenComparing(WorklistItem::getBookingId))
                .toList();
    }
}
