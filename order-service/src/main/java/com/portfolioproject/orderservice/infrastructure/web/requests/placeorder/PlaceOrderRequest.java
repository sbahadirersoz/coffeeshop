package com.portfolioproject.orderservice.infrastructure.web.requests.placeorder;

import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderCommand;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;
import java.util.UUID;

public record PlaceOrderRequest(int tableNo, @NotEmpty List<PlaceOrderCommand.Item>items)
{
    public PlaceOrderCommand  toCommand(UUID waiterID, String waiterUsername)
    {
        return new PlaceOrderCommand
                (
                        tableNo,waiterID,waiterUsername,items
                );
    }
}
