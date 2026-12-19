package com.portfolioproject.kitchenservice.infrastructure.messaging.messages;

import java.util.List;
import java.util.UUID;

public record OrderPlacedMessage(UUID orderId, int tableNo, List<Line> lines)
{
   public record Line(String name, int quantity)
    {}
}
