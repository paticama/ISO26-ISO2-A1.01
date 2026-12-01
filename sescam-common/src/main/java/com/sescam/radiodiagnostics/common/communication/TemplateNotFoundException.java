package com.sescam.radiodiagnostics.common.communication;

/** Raised when no message template is configured for a notification type. */
public class TemplateNotFoundException extends NotificationException {

    public TemplateNotFoundException(String message) {
        super(NotificationErrorCode.TEMPLATE_NOT_FOUND, message);
    }
}
