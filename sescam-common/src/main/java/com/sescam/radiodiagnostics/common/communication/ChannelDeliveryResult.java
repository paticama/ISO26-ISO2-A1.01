package com.sescam.radiodiagnostics.common.communication;

import java.time.Instant;

/**
 * Result returned by {@link MessagingGateway} for an external channel dispatch attempt.
 */
public record ChannelDeliveryResult(
        NotificationChannel channel,
        boolean delivered,
        String providerMessageId,
        String errorMessage,
        Instant timestamp
) {
    public static ChannelDeliveryResult success(NotificationChannel channel, String providerMessageId, Instant timestamp) {
        return new ChannelDeliveryResult(channel, true, providerMessageId, null, timestamp);
    }

    public static ChannelDeliveryResult failure(NotificationChannel channel, String errorMessage, Instant timestamp) {
        return new ChannelDeliveryResult(channel, false, null, errorMessage, timestamp);
    }
}
