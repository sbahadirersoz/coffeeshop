package com.portfolioproject.orderservice.infrastructure.messaging.messages;

import java.util.UUID;

public record OrderCancelledMessage(UUID orderId) {
}
