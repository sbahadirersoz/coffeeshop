package com.portfolioproject.orderservice.application.commands.placeorder;

import java.util.List;
import java.util.UUID;

public record PlaceOrderCommand(int tableNo, UUID waiterId, String waiterUsername, List<Item> items)
{
    public record Item(UUID menuItemId, int quantity) {}

}
