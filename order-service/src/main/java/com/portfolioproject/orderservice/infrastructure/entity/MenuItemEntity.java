package com.portfolioproject.orderservice.infrastructure.entity;

import com.portfolioproject.orderservice.domain.valueobjects.menu.MenuItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.UUID;

// read-only here: rows come from the Flyway seed, order-service never writes the menu
@Entity
@Table(name = "menu_items")
public class MenuItemEntity
{
    @Id
    private UUID id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal price;

    protected MenuItemEntity() {
    }

    public MenuItem toDomain() {
        return new MenuItem(id, name, price);
    }
}
