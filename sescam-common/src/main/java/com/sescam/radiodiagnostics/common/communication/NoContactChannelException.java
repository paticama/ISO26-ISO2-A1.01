package com.sescam.radiodiagnostics.common.communication;

/** Raised when an operation explicitly requires an external contact channel and none exists (A4). */
public class NoContactChannelException extends NotificationException {

    public NoContactChannelException(String message) {
        super(NotificationErrorCode.NO_CONTACT_CHANNEL, message);
    }
}
