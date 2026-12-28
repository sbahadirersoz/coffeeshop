package com.portfolioproject.orderservice.infrastructure.messaging.messages;

import java.util.UUID;

public record OrderReadyMessage(UUID orderId) {
}
