package com.portfolioproject.orderservice.domain.valueobjects.menu;

import java.math.BigDecimal;
import java.util.UUID;

public record MenuItem(UUID id, String name, BigDecimal price)
{

}
