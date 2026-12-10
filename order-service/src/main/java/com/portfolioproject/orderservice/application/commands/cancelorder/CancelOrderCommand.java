package com.portfolioproject.orderservice.application.commands.cancelorder;

import java.util.UUID;

public record CancelOrderCommand(UUID orderId) {
}
