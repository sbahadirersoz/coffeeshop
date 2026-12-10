package com.portfolioproject.orderservice.domain.valueobjects.order;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.domain.error.OrderErrors;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderLine(UUID menuItemID, String name, BigDecimal  unitPrice, int quantity)
{

    public static Result<OrderLine>create(UUID menuItemID, String name, BigDecimal  unitPrice, int quantity)
    {
        if (quantity<=0) return Result.failure(OrderErrors.ITEM_QUANTITY_CANT_BE_ZERO_OR_NEGATIVE);
        if (unitPrice == null || unitPrice.signum() < 0) return Result.failure(OrderErrors.ITEM_PRICE_CANT_BE_NEGATIVE);
        return Result.success(new OrderLine(menuItemID, name, unitPrice, quantity));
    }
}
