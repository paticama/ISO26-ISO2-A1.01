package com.sescam.radiodiagnostics.communication.repository;

import com.sescam.radiodiagnostics.common.communication.NotificationType;
import com.sescam.radiodiagnostics.communication.domain.NotificationTemplate;

import java.util.Optional;

public interface NotificationTemplateRepository {

    Optional<NotificationTemplate> findByType(NotificationType type);
}
