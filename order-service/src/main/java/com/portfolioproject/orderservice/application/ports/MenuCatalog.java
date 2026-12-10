package com.portfolioproject.orderservice.application.ports;

import com.portfolioproject.orderservice.domain.valueobjects.menu.MenuItem;

import java.util.Optional;
import java.util.UUID;

public interface MenuCatalog
{
    Optional<MenuItem>findByID(UUID id);
}
