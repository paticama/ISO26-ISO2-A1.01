package com.sescam.radiodiagnostics.communication.service;

import com.sescam.radiodiagnostics.common.admissions.BookingChangedEvent;
import com.sescam.radiodiagnostics.common.admissions.BookingStatus;
import com.sescam.radiodiagnostics.common.communication.ChannelDeliveryResult;
import com.sescam.radiodiagnostics.common.communication.DuplicateNotificationEventException;
import com.sescam.radiodiagnostics.common.communication.InvalidNotificationDataException;
import com.sescam.radiodiagnostics.common.communication.MessagingGateway;
import com.sescam.radiodiagnostics.common.communication.NotificationChannel;
import com.sescam.radiodiagnostics.common.communication.NotificationDTO;
import com.sescam.radiodiagnostics.common.communication.NotificationDeliveryStatus;
import com.sescam.radiodiagnostics.common.communication.NotificationNotFoundException;
import com.sescam.radiodiagnostics.common.communication.NotificationService;
import com.sescam.radiodiagnostics.common.communication.NotificationType;
import com.sescam.radiodiagnostics.common.communication.TemplateNotFoundException;
import com.sescam.radiodiagnostics.common.communication.UnauthorizedNotificationAccessException;
import com.sescam.radiodiagnostics.common.diagnostics.ReportAvailabilityEvent;
import com.sescam.radiodiagnostics.common.patients.PreferredNotificationChannel;
import com.sescam.radiodiagnostics.common.security.AccessControlService;
import com.sescam.radiodiagnostics.common.security.AuditEventDTO;
import com.sescam.radiodiagnostics.common.security.AuditService;
import com.sescam.radiodiagnostics.communication.domain.Notification;
import com.sescam.radiodiagnostics.communication.domain.NotificationPolicy;
import com.sescam.radiodiagnostics.communication.domain.NotificationTemplate;
import com.sescam.radiodiagnostics.communication.domain.PatientContactProfile;
import com.sescam.radiodiagnostics.communication.domain.ScheduledReminder;
import com.sescam.radiodiagnostics.communication.internal.NotificationContentSanitizer;
import com.sescam.radiodiagnostics.communication.internal.NotificationPolicyGateway;
import com.sescam.radiodiagnostics.communication.internal.PatientContactGateway;
import com.sescam.radiodiagnostics.communication.repository.NotificationRepository;
import com.sescam.radiodiagnostics.communication.repository.NotificationTemplateRepository;
import com.sescam.radiodiagnostics.communication.repository.ScheduledReminderRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Realization of UC-PAT-03: Notify Patient (C8 sescam-communication v1.0.0).
 */
public class NotificationServiceImpl implements NotificationService {

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final NotificationRepository notificationRepository;
    private final ScheduledReminderRepository reminderRepository;
    private final NotificationTemplateRepository templateRepository;
    private final PatientContactGateway patientGateway;
    private final NotificationPolicyGateway policyGateway;
    private final MessagingGateway messagingGateway;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final Clock clock;

    public NotificationServiceImpl(NotificationRepository notificationRepository,
                                   ScheduledReminderRepository reminderRepository,
                                   NotificationTemplateRepository templateRepository,
                                   PatientContactGateway patientGateway,
                                   NotificationPolicyGateway policyGateway,
                                   MessagingGateway messagingGateway,
                                   AccessControlService accessControlService,
                                   AuditService auditService) {
        this(notificationRepository, reminderRepository, templateRepository, patientGateway,
                policyGateway, messagingGateway, accessControlService, auditService, Clock.systemUTC());
    }

    public NotificationServiceImpl(NotificationRepository notificationRepository,
                                   ScheduledReminderRepository reminderRepository,
                                   NotificationTemplateRepository templateRepository,
                                   PatientContactGateway patientGateway,
                                   NotificationPolicyGateway policyGateway,
                                   MessagingGateway messagingGateway,
                                   AccessControlService accessControlService,
                                   AuditService auditService,
                                   Clock clock) {
        this.notificationRepository = Objects.requireNonNull(notificationRepository);
        this.reminderRepository = Objects.requireNonNull(reminderRepository);
        this.templateRepository = Objects.requireNonNull(templateRepository);
        this.patientGateway = Objects.requireNonNull(patientGateway);
        this.policyGateway = Objects.requireNonNull(policyGateway);
        this.messagingGateway = Objects.requireNonNull(messagingGateway);
        this.accessControlService = Objects.requireNonNull(accessControlService);
        this.auditService = Objects.requireNonNull(auditService);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public NotificationDTO handleBookingChanged(BookingChangedEvent event, String examTypeCode, String location) {
        if (event == null || isBlank(event.bookingId()) || isBlank(event.patientId()) || event.status() == null) {
            throw new InvalidNotificationDataException("BookingChangedEvent requires bookingId, patientId, and status.");
        }
        Instant occurredAt = event.occurredAt() != null ? event.occurredAt() : clock.instant();
        String eventId = "BOOKING:" + event.bookingId().trim() + ":" + event.status() + ":" + occurredAt;
        checkNotDuplicate(eventId, event.patientId(), "SYSTEM");

        NotificationType type = mapBookingStatus(event.status());
        if (event.status() == BookingStatus.CANCELLED || event.status() == BookingStatus.RESCHEDULED
                || event.status() == BookingStatus.EXECUTED) {
            suppressExistingReminders(event.bookingId().trim(), clock.instant());
        }

        if (event.status() == BookingStatus.BOOKED || event.status() == BookingStatus.RESCHEDULED) {
            scheduleAppointmentReminder(event, examTypeCode, location);
        }

        String formattedStart = event.scheduledStart() != null
                ? DATE_TIME_FMT.format(event.scheduledStart())
                : "scheduled date";
        String safeLocation = isBlank(location) ? "Radiodiagnostics Department" : location.trim();

        Map<String, String> vars = Map.of(
                "bookingId", event.bookingId().trim(),
                "scheduledStart", formattedStart,
                "location", safeLocation
        );

        Notification notification = dispatchNotification(
                eventId,
                event.patientId().trim(),
                type,
                vars,
                event.bookingId().trim(),
                null,
                null,
                occurredAt,
                true
        );
        return notification.toDTO();
    }

    @Override
    public NotificationDTO handleReportAvailable(ReportAvailabilityEvent event) {
        if (event == null || isBlank(event.reportId()) || isBlank(event.patientId()) || isBlank(event.executionId())) {
            throw new InvalidNotificationDataException(
                    "ReportAvailabilityEvent requires reportId, executionId, and patientId.");
        }
        Instant occurredAt = event.occurredAt() != null ? event.occurredAt() : clock.instant();
        String kind = event.addendum() ? "ADDENDUM" : "FINAL";
        String eventId = "REPORT:" + event.reportId().trim() + ":" + kind + ":" + occurredAt;
        checkNotDuplicate(eventId, event.patientId(), "SYSTEM");

        String reportKindLabel = event.addendum()
                ? "updated diagnostic report addendum"
                : "diagnostic report";

        Map<String, String> vars = Map.of(
                "reportId", event.reportId().trim(),
                "reportKind", reportKindLabel
        );

        Notification notification = dispatchNotification(
                eventId,
                event.patientId().trim(),
                NotificationType.REPORT_AVAILABLE,
                vars,
                null,
                event.reportId().trim(),
                event.executionId().trim(),
                occurredAt,
                true
        );
        return notification.toDTO();
    }

    @Override
    public List<NotificationDTO> processDueReminders(Instant asOf) {
        Instant effectiveTime = asOf != null ? asOf : clock.instant();
        NotificationPolicy policy = policyGateway.getPolicy();
        List<NotificationDTO> dispatched = new ArrayList<>();

        for (ScheduledReminder reminder : reminderRepository.findAllActive()) {
            if (reminder.isPreparationDue(effectiveTime)) {
                Optional<String> prep = policyGateway.findPreparationInstructions(reminder.getExamTypeCode());
                if (prep.isPresent() && !prep.get().isBlank()) {
                    String prepEventId = "PREP:" + reminder.getReminderId() + ":" + reminder.getAppointmentStartInstant();
                    if (!notificationRepository.existsByEventId(prepEventId)) {
                        Notification n = dispatchNotification(
                                prepEventId,
                                reminder.getPatientId(),
                                NotificationType.PREPARATION_INSTRUCTIONS,
                                Map.of(
                                        "bookingId", reminder.getBookingId(),
                                        "scheduledStart", DATE_TIME_FMT.format(reminder.getScheduledStart()),
                                        "preparation", prep.get().trim()
                                ),
                                reminder.getBookingId(),
                                null,
                                null,
                                effectiveTime,
                                !policy.isInQuietHours(effectiveTime)
                        );
                        dispatched.add(n.toDTO());
                    }
                }
                reminder.markPreparationDispatched();
                reminderRepository.save(reminder);
            }

            if (reminder.isReminderDue(effectiveTime)) {
                String remEventId = "REMINDER:" + reminder.getReminderId() + ":" + reminder.getAppointmentStartInstant();
                if (!notificationRepository.existsByEventId(remEventId)) {
                    Notification n = dispatchNotification(
                            remEventId,
                            reminder.getPatientId(),
                            NotificationType.APPOINTMENT_REMINDER,
                            Map.of(
                                    "bookingId", reminder.getBookingId(),
                                    "scheduledStart", DATE_TIME_FMT.format(reminder.getScheduledStart()),
                                    "location", isBlank(reminder.getLocation())
                                            ? "Radiodiagnostics Department"
                                            : reminder.getLocation()
                            ),
                            reminder.getBookingId(),
                            null,
                            null,
                            effectiveTime,
                            !policy.isInQuietHours(effectiveTime)
                    );
                    dispatched.add(n.toDTO());
                }
                reminder.markReminderDispatched();
                reminderRepository.save(reminder);
            }
        }
        return dispatched;
    }

    @Override
    public List<NotificationDTO> retryFailedNotifications(Instant asOf) {
        Instant effectiveTime = asOf != null ? asOf : clock.instant();
        NotificationPolicy policy = policyGateway.getPolicy();
        List<NotificationDTO> processed = new ArrayList<>();

        for (Notification notification : notificationRepository.findAll()) {
            boolean shouldAttempt = notification.canRetry()
                    || (notification.hasPendingExternal() && !policy.isInQuietHours(effectiveTime));
            if (!shouldAttempt) {
                continue;
            }
            PatientContactProfile profile = patientGateway.getContactProfile(notification.getPatientId());
            attemptExternalChannels(notification, profile, effectiveTime);
            notificationRepository.save(notification);
            auditDeliveryOutcome(notification);
            processed.add(notification.toDTO());
        }
        return processed;
    }

    @Override
    public List<NotificationDTO> listPatientInbox(String patientId, String actorId, String actorRole) {
        if (isBlank(patientId)) {
            throw new InvalidNotificationDataException("patientId is mandatory.");
        }
        ensurePatientAccess(patientId.trim(), actorId, actorRole, null);
        List<NotificationDTO> list = notificationRepository.findByPatientId(patientId.trim()).stream()
                .map(Notification::toDTO)
                .toList();
        audit("NOTIFICATION_INBOX_VIEWED", actorId, patientId.trim(),
                list.size() + " notification(s) viewed");
        return list;
    }

    @Override
    public NotificationDTO getNotification(String notificationId, String actorId, String actorRole) {
        Notification notification = loadOwnedNotification(notificationId, actorId, actorRole);
        audit("NOTIFICATION_VIEWED", actorId, notification.getNotificationId(),
                "Notification read for patient " + notification.getPatientId());
        return notification.toDTO();
    }

    @Override
    public NotificationDTO markAsRead(String notificationId, String actorId, String actorRole) {
        Notification notification = loadOwnedNotification(notificationId, actorId, actorRole);
        notification.markRead();
        notificationRepository.save(notification);
        audit("NOTIFICATION_MARKED_READ", actorId, notification.getNotificationId(),
                "Marked as read by patient " + notification.getPatientId());
        return notification.toDTO();
    }

    @Override
    public List<NotificationDTO> listChannelIssues(String actorId, String actorRole) {
        if (!accessControlService.canManageNotifications(actorId, actorRole)) {
            audit("NOTIFICATION_ACCESS_DENIED", actorId, null, "Role denied: " + actorRole);
            throw new UnauthorizedNotificationAccessException(
                    "Role '" + actorRole + "' is not allowed to view notification channel issues.");
        }
        List<NotificationDTO> issues = notificationRepository.findAll().stream()
                .filter(Notification::isMissingContactChannel)
                .map(Notification::toDTO)
                .toList();
        audit("NOTIFICATION_CHANNEL_ISSUES_VIEWED", actorId, null,
                issues.size() + " missing-channel flag(s) returned");
        return issues;
    }

    private Notification dispatchNotification(String eventId,
                                              String patientId,
                                              NotificationType type,
                                              Map<String, String> vars,
                                              String linkedAppointmentId,
                                              String linkedReportId,
                                              String linkedExecutionId,
                                              Instant scheduledFor,
                                              boolean sendExternalNow) {
        NotificationTemplate template = templateRepository.findByType(type)
                .orElseThrow(() -> new TemplateNotFoundException("No notification template configured for " + type));
        String title = NotificationContentSanitizer.sanitizeForExternalChannel(template.renderSubject(vars));
        String body = NotificationContentSanitizer.sanitizeForExternalChannel(template.renderBody(vars));

        PatientContactProfile profile = patientGateway.getContactProfile(patientId);
        NotificationPolicy policy = policyGateway.getPolicy();

        boolean optedOut = profile.isOptedOutCompletely();
        boolean missingChannel = !optedOut && resolveTargetChannels(profile).isEmpty();

        Notification notification = new Notification(
                "NOTIF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT),
                eventId,
                patientId,
                type,
                title,
                body,
                policy.maxRetries(),
                missingChannel,
                linkedAppointmentId,
                linkedReportId,
                linkedExecutionId,
                scheduledFor,
                clock.instant()
        );

        if (!optedOut && !missingChannel) {
            List<NotificationChannel> targets = resolveTargetChannels(profile);
            if (!sendExternalNow) {
                targets.forEach(notification::markExternalPending);
            } else {
                deliverToChannels(notification, profile, targets, clock.instant());
            }
        }

        notificationRepository.save(notification);
        auditDeliveryOutcome(notification);
        return notification;
    }

    private void attemptExternalChannels(Notification notification, PatientContactProfile profile, Instant now) {
        if (profile.isOptedOutCompletely()) {
            return;
        }
        List<NotificationChannel> retryTargets = new ArrayList<>();
        for (Map.Entry<NotificationChannel, NotificationDeliveryStatus> entry : notification.getChannelStatuses().entrySet()) {
            if (entry.getKey() != NotificationChannel.PORTAL_INBOX
                    && (entry.getValue() == NotificationDeliveryStatus.FAILED
                    || entry.getValue() == NotificationDeliveryStatus.PENDING)) {
                retryTargets.add(entry.getKey());
            }
        }
        if (!retryTargets.isEmpty()) {
            deliverToChannels(notification, profile, retryTargets, now);
        }
    }

    private void deliverToChannels(Notification notification,
                                   PatientContactProfile profile,
                                   List<NotificationChannel> channels,
                                   Instant now) {
        String safeTitle = NotificationContentSanitizer.sanitizeForExternalChannel(notification.getTitle());
        String safeBody = NotificationContentSanitizer.sanitizeForExternalChannel(notification.getMessage());

        for (NotificationChannel channel : channels) {
            String address = profile.addressFor(channel);
            if (isBlank(address)) {
                notification.markExternalFailed(channel, "Missing contact address for " + channel, now);
                continue;
            }
            try {
                ChannelDeliveryResult result = messagingGateway.send(address, channel, safeTitle, safeBody);
                if (result != null && result.delivered()) {
                    notification.markExternalSent(channel, result.timestamp() != null ? result.timestamp() : now);
                } else {
                    String err = result != null && !isBlank(result.errorMessage())
                            ? result.errorMessage()
                            : "Gateway rejected delivery on " + channel;
                    notification.markExternalFailed(channel, err, now);
                }
            } catch (RuntimeException ex) {
                notification.markExternalFailed(channel, ex.getMessage(), now);
            }
        }
    }

    private List<NotificationChannel> resolveTargetChannels(PatientContactProfile profile) {
        if (profile.isOptedOutCompletely()) {
            return List.of();
        }
        Set<NotificationChannel> optedOut = profile.effectiveOptOuts();
        List<NotificationChannel> targets = new ArrayList<>();

        NotificationChannel preferred = mapPreferred(profile.preferredChannel());
        if (preferred != null && !optedOut.contains(preferred) && !isBlank(profile.addressFor(preferred))) {
            targets.add(preferred);
        } else {
            if (!optedOut.contains(NotificationChannel.EMAIL) && !isBlank(profile.addressFor(NotificationChannel.EMAIL))) {
                targets.add(NotificationChannel.EMAIL);
            } else if (!optedOut.contains(NotificationChannel.SMS) && !isBlank(profile.addressFor(NotificationChannel.SMS))) {
                targets.add(NotificationChannel.SMS);
            }
        }
        if (profile.pushEnabled() && !optedOut.contains(NotificationChannel.PUSH) && !targets.contains(NotificationChannel.PUSH)) {
            targets.add(NotificationChannel.PUSH);
        }
        return targets;
    }

    private static NotificationChannel mapPreferred(PreferredNotificationChannel preferred) {
        if (preferred == null) {
            return null;
        }
        return switch (preferred) {
            case EMAIL -> NotificationChannel.EMAIL;
            case SMS, PHONE -> NotificationChannel.SMS;
            case POSTAL, NONE -> null;
        };
    }

    private void scheduleAppointmentReminder(BookingChangedEvent event, String examTypeCode, String location) {
        if (event.scheduledStart() == null) {
            return;
        }
        NotificationPolicy policy = policyGateway.getPolicy();
        Instant appointmentInstant = event.scheduledStart().toInstant(ZoneOffset.UTC);
        Instant reminderDueAt = appointmentInstant.minus(policy.reminderOffsetHours(), ChronoUnit.HOURS);
        Instant prepDueAt = appointmentInstant.minus(policy.preparationOffsetHours(), ChronoUnit.HOURS);

        ScheduledReminder reminder = new ScheduledReminder(
                "REM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT),
                event.bookingId().trim(),
                event.patientId().trim(),
                examTypeCode,
                location,
                event.scheduledStart(),
                appointmentInstant,
                reminderDueAt,
                prepDueAt
        );
        reminderRepository.save(reminder);
    }

    private void suppressExistingReminders(String bookingId, Instant now) {
        reminderRepository.findActiveByBookingId(bookingId).ifPresent(rem -> {
            rem.deactivate();
            reminderRepository.save(rem);
        });
        for (Notification existing : notificationRepository.findByLinkedAppointmentId(bookingId)) {
            if (existing.getType() == NotificationType.APPOINTMENT_REMINDER
                    || existing.getType() == NotificationType.PREPARATION_INSTRUCTIONS) {
                existing.suppressPendingExternal(now);
                notificationRepository.save(existing);
            }
        }
    }

    private static NotificationType mapBookingStatus(BookingStatus status) {
        return switch (status) {
            case BOOKED, CONFIRMED, PENDING, EXECUTED -> NotificationType.APPOINTMENT_BOOKED;
            case RESCHEDULED -> NotificationType.APPOINTMENT_RESCHEDULED;
            case CANCELLED -> NotificationType.APPOINTMENT_CANCELLED;
        };
    }

    private void checkNotDuplicate(String eventId, String patientId, String actorId) {
        if (notificationRepository.existsByEventId(eventId)) {
            audit("NOTIFICATION_DUPLICATE_IGNORED", actorId, eventId,
                    "Duplicate event ignored for patient " + patientId);
            throw new DuplicateNotificationEventException("Event '" + eventId + "' was already processed.");
        }
    }

    private Notification loadOwnedNotification(String notificationId, String actorId, String actorRole) {
        if (isBlank(notificationId)) {
            throw new InvalidNotificationDataException("notificationId is mandatory.");
        }
        if (!accessControlService.canConsultNotifications(actorId, actorRole)) {
            audit("NOTIFICATION_ACCESS_DENIED", actorId, notificationId, "Role denied: " + actorRole);
            throw new UnauthorizedNotificationAccessException(
                    "Role '" + actorRole + "' is not allowed to access patient notifications.");
        }
        Notification notification = notificationRepository.findById(notificationId.trim())
                .orElseThrow(() -> new NotificationNotFoundException(
                        "Notification '" + notificationId + "' was not found."));
        if (!notification.getPatientId().equals(actorId.trim())) {
            audit("NOTIFICATION_ACCESS_DENIED", actorId, notification.getNotificationId(),
                    "Notification belongs to another patient");
            throw new UnauthorizedNotificationAccessException("You can only access your own notifications.");
        }
        return notification;
    }

    private void ensurePatientAccess(String patientId, String actorId, String actorRole, String targetId) {
        if (!accessControlService.canConsultNotifications(actorId, actorRole)) {
            audit("NOTIFICATION_ACCESS_DENIED", actorId, targetId, "Role denied: " + actorRole);
            throw new UnauthorizedNotificationAccessException(
                    "Role '" + actorRole + "' is not allowed to access patient notifications.");
        }
        if (!patientId.equals(actorId.trim())) {
            audit("NOTIFICATION_ACCESS_DENIED", actorId, targetId,
                    "Attempted to read inbox of patient " + patientId);
            throw new UnauthorizedNotificationAccessException("You can only access your own notifications.");
        }
    }

    private void auditDeliveryOutcome(Notification notification) {
        String action = switch (notification.getOverallStatus()) {
            case FAILED -> "NOTIFICATION_DELIVERY_FAILED";
            case PORTAL_ONLY -> notification.isMissingContactChannel()
                    ? "NOTIFICATION_MISSING_CHANNEL"
                    : "NOTIFICATION_PORTAL_ONLY_DELIVERED";
            case PENDING -> "NOTIFICATION_DEFERRED_QUIET_HOURS";
            case SENT -> "NOTIFICATION_DELIVERED";
            case SUPPRESSED -> "NOTIFICATION_SUPPRESSED";
        };
        audit(action, "SYSTEM", notification.getNotificationId(),
                "type=" + notification.getType()
                        + ", patient=" + notification.getPatientId()
                        + ", status=" + notification.getOverallStatus()
                        + ", attempts=" + notification.getAttemptCount());
    }

    private void audit(String action, String actorId, String targetId, String details) {
        auditService.recordEvent(new AuditEventDTO(
                action,
                actorId == null || actorId.isBlank() ? "SYSTEM" : actorId,
                targetId,
                null,
                "NOTIFICATION",
                details,
                clock.instant()
        ));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
