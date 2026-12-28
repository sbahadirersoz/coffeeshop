package com.portfolioproject.kitchenservice.infrastructure.messaging.messages;

import java.util.UUID;

public record OrderReadyMessage(UUID orderId) {
}
