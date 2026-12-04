package com.portfolioproject.orderservice.domain.valueobjects.order;

import java.util.EnumSet;
import java.util.Set;

public enum OrderStatus
{
    PLACED,
    PREPARING,
    READY,
    PAID,
    CANCELLED;
    public static final Set<OrderStatus> OPEN = Set.copyOf(EnumSet.of(PLACED, PREPARING, READY));

}
