package com.sescam.radiodiagnostics.admissions.repository;

import com.sescam.radiodiagnostics.admissions.domain.WorklistItem;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WorklistRepository {
    WorklistItem save(WorklistItem item);

    Optional<WorklistItem> findByBookingId(String bookingId);

    void remove(String bookingId);

    List<WorklistItem> findByDate(LocalDate date);
}
