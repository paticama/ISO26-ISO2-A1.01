package com.sescam.radiodiagnostics.orders.repository;

import com.sescam.radiodiagnostics.orders.domain.DiagnosticOrder;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryOrderRepository implements OrderRepository {

    private final Map<String, DiagnosticOrder> storage = new ConcurrentHashMap<>();

    @Override
    public DiagnosticOrder save(DiagnosticOrder order) {
        storage.put(order.getId(), order);
        return order;
    }

    @Override
    public Optional<DiagnosticOrder> findById(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(storage.get(id));
    }

    @Override
    public List<DiagnosticOrder> findByOrderedBy(String orderedBy) {
        return storage.values().stream().filter(order -> order.getOrderedBy().equals(orderedBy)).toList();
    }

    @Override
    public List<DiagnosticOrder> findAll() {
        return List.copyOf(storage.values());
    }

    @Override
    public long count() {
        return storage.size();
    }
}
