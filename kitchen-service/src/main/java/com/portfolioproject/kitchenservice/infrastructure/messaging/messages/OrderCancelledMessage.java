package com.portfolioproject.kitchenservice.infrastructure.messaging.messages;

import java.util.UUID;

public record OrderCancelledMessage(UUID orderId) {
}
