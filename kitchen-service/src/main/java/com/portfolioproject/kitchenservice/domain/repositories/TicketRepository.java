package com.portfolioproject.kitchenservice.domain.repositories;

import com.portfolioproject.kitchenservice.domain.aggregates.TicketAggregate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TicketRepository {
    Optional<TicketAggregate> findByID(UUID orderId);

    boolean exists(UUID orderId);

    //   List<TicketAggregate> findOpen()     NEW or PREPARING, oldest receivedAt first
    List<TicketAggregate> findOpen();

    void save(TicketAggregate aggregate);
}
