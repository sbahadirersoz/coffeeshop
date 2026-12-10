package com.portfolioproject.orderservice.infrastructure.repositories;

import com.portfolioproject.orderservice.infrastructure.entity.MenuItemEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SpringDataMenuItemRepository extends JpaRepository<MenuItemEntity, UUID> {
}
