package com.sescam.radiodiagnostics.orders.repository;

import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;

import java.util.List;
import java.util.Optional;

public interface OrderRepository {

    DiagnosticOrder save(DiagnosticOrder order);

    Optional<DiagnosticOrder> findById(String id);

    /** Orders prescribed by one physician, in no particular order. */
    List<DiagnosticOrder> findByOrderedBy(String orderedBy);

    /** Returns a snapshot of all persisted orders, in no particular order. */
    List<DiagnosticOrder> findAll();

    long count();
}
