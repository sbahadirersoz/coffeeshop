package com.portfolioproject.orderservice.domain.error;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.ErrorDetails;

public class OrderErrors {

    private OrderErrors() {
    }
    public static final ErrorDetails INVALID_STATUS_TRANSITION = new ErrorDetails("Invalid order status transition","Order.Status.Invalid");
    public static final ErrorDetails MENU_ITEM_NOT_FOUND = new ErrorDetails("Given item id not found in menu","Order.Menu.Item.NotFound");
    public static final ErrorDetails ITEM_QUANTITY_CANT_BE_ZERO_OR_NEGATIVE = new ErrorDetails("Item quantity can't be zero or negative","Order.Item.Quantity.Invalid");
    public static final ErrorDetails ITEM_PRICE_CANT_BE_NEGATIVE = new ErrorDetails("Item price can't be negative","Order.Item.Price.Invalid");
    public static final ErrorDetails TABLE_NUMBER_INVALID = new ErrorDetails("Table number must be greater than zero","Order.TableNumber.Invalid");
    public static final ErrorDetails TABLE_NUMBER_OVER_MAX_TABLE_NUMBER = new ErrorDetails("Table number can't be over the max table number","Order.TableNumber.OverMax");
    public static final ErrorDetails FOR_PLACE_A_ORDER_NEEDS_AT_LEAST_ONE_ORDER_LINE = new ErrorDetails("An order needs at least one order line","Order.Lines.Empty");
    public static final ErrorDetails ORDER_NOT_FOUND = new ErrorDetails("An order not found","Order.NotFound");


}
