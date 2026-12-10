package com.portfolioproject.orderservice.infrastructure.repositories;

import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import com.portfolioproject.orderservice.infrastructure.entity.OrderEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface SpringDataOrderRepository extends JpaRepository<OrderEntity, UUID> {

    List<OrderEntity> findByTableNoAndStatusIn(int tableNo, Collection<OrderStatus> statuses);

    List<OrderEntity> findOrderEntityByWaiterId(UUID waiterId);

    List<OrderEntity> findOrderEntityByStatus(OrderStatus status);
}
