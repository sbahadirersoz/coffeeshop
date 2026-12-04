package com.portfolioproject.orderservice.domain.repositories;

import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderID;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository
{
    Optional<OrderAggregate>findByID(OrderID  id);
    List<OrderAggregate>findOpenOrdersByTable(int tableNo);
    List<OrderAggregate>findByWaiterID(UUID waiterID);
    List<OrderAggregate>findByOrderStatus(OrderStatus status);




    void  save(OrderAggregate aggregate);

}
