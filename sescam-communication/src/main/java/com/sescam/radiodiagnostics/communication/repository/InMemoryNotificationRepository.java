package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.Notification;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryNotificationRepository implements NotificationRepository {

    private final Map<String, Notification> byId = new ConcurrentHashMap<>();
    private final Map<String, String> eventIndex = new ConcurrentHashMap<>();

    @Override
    public Notification save(Notification notification) {
        byId.put(notification.getNotificationId(), notification);
        eventIndex.put(notification.getEventId(), notification.getNotificationId());
        return notification;
    }

    @Override
    public Optional<Notification> findById(String notificationId) {
        return Optional.ofNullable(byId.get(notificationId));
    }

    @Override
    public boolean existsByEventId(String eventId) {
        return eventIndex.containsKey(eventId);
    }

    @Override
    public List<Notification> findByPatientId(String patientId) {
        return byId.values().stream()
                .filter(n -> n.getPatientId().equals(patientId))
                .sorted(Comparator.comparing(Notification::getCreatedAt).reversed())
                .toList();
    }

    @Override
    public List<Notification> findByLinkedAppointmentId(String bookingId) {
        return byId.values().stream()
                .filter(n -> bookingId.equals(n.getLinkedAppointmentId()))
                .toList();
    }

    @Override
    public List<Notification> findAll() {
        return byId.values().stream()
                .sorted(Comparator.comparing(Notification::getCreatedAt).reversed())
                .toList();
    }
}
