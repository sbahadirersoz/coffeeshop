package com.portfolioproject.orderservice.infrastructure;

import com.portfolioproject.orderservice.TestcontainersConfig;
import com.portfolioproject.orderservice.application.ports.MenuCatalog;
import com.portfolioproject.orderservice.domain.valueobjects.menu.MenuItem;
import com.portfolioproject.orderservice.infrastructure.adapters.MenuCatalogAdapter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Reads the menu seeded by V1__create_orders_and_menu.sql from a real Postgres.
@DataJpaTest
@Import({TestcontainersConfig.class, MenuCatalogAdapter.class})
class MenuCatalogAdapterTest {

    private static final UUID LATTE = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Autowired
    private MenuCatalog menu;

    @Test
    void seededItem_isFoundWithNameAndPrice() {
        assertThat(menu.findByID(LATTE)).contains(new MenuItem(LATTE, "Latte", new BigDecimal("90.00")));
    }

    @Test
    void unknownItem_isEmpty() {
        assertThat(menu.findByID(UUID.randomUUID())).isEmpty();
    }
}
