package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.communication.domain.Notification;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository {

    Notification save(Notification notification);

    Optional<Notification> findById(String notificationId);

    boolean existsByEventId(String eventId);

    List<Notification> findByPatientId(String patientId);

    List<Notification> findByLinkedAppointmentId(String bookingId);

    List<Notification> findAll();
}
