package com.sescam.radiodiagnostics.common.communication;

/**
 * Outbound port to external messaging providers (SMS, e-mail, mobile push) used by C8 (sescam-communication).
 */
public interface MessagingGateway {

    /**
     * Dispatches a non-clinical notification message to an external contact address.
     */
    ChannelDeliveryResult send(String recipientAddress, NotificationChannel channel, String subject, String body);
}
