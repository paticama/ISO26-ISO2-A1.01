package com.sescam.radiodiagnostics.communication.internal;

import com.sescam.radiodiagnostics.common.communication.ChannelDeliveryResult;
import com.sescam.radiodiagnostics.common.communication.MessagingGateway;
import com.sescam.radiodiagnostics.common.communication.NotificationChannel;

import java.time.Clock;
import java.util.UUID;

/** Stand-in external messaging adapter when C9 external provider is not connected. */
public class NoOpMessagingGateway implements MessagingGateway {

    private final Clock clock;

    public NoOpMessagingGateway() {
        this(Clock.systemUTC());
    }

    public NoOpMessagingGateway(Clock clock) {
        this.clock = clock;
    }

    @Override
    public ChannelDeliveryResult send(String recipientAddress, NotificationChannel channel, String subject, String body) {
        if (recipientAddress == null || recipientAddress.isBlank()) {
            return ChannelDeliveryResult.failure(channel, "Missing recipient address", clock.instant());
        }
        return ChannelDeliveryResult.success(channel, "MSG-" + UUID.randomUUID().toString().substring(0, 8), clock.instant());
    }
}
