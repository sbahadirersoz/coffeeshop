package com.portfolioproject.orderservice.infrastructure.adapters;

import com.portfolioproject.orderservice.application.ports.MenuCatalog;
import com.portfolioproject.orderservice.domain.valueobjects.menu.MenuItem;
import com.portfolioproject.orderservice.infrastructure.entity.MenuItemEntity;
import com.portfolioproject.orderservice.infrastructure.repositories.SpringDataMenuItemRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class MenuCatalogAdapter implements MenuCatalog {

    private final SpringDataMenuItemRepository repository;

    public MenuCatalogAdapter(SpringDataMenuItemRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<MenuItem> findByID(UUID id)
    {
        return repository.findById(id).map(MenuItemEntity::toDomain);
    }
}
