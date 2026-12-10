package com.portfolioproject.orderservice.domain;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

// Contract: OrderLine is a record (menuItemId, name, unitPrice, quantity).
// OrderLine.create(...) validates: quantity > 0, unitPrice not null and >= 0. Name and price are a snapshot of the menu.
class OrderLineTest {

    private static final UUID LATTE = UUID.randomUUID();

    @Test
    void create_valid_keepsValues() {
        Result<OrderLine> result = OrderLine.create(LATTE, "Latte", new BigDecimal("45.50"), 2);

        assertThat(result.isSuccess()).isTrue();
        OrderLine line = result.getValue();
        assertThat(line.menuItemID()).isEqualTo(LATTE);
        assertThat(line.name()).isEqualTo("Latte");
        assertThat(line.unitPrice()).isEqualByComparingTo("45.50");
        assertThat(line.quantity()).isEqualTo(2);
    }

    @Test
    void create_zeroQuantity_fails() {
        Result<OrderLine> result = OrderLine.create(LATTE, "Latte", new BigDecimal("45.50"), 0);

        assertThat(result.isFailure()).isTrue();
        assertThat(result.getError()).isEqualTo(OrderErrors.ITEM_QUANTITY_CANT_BE_ZERO_OR_NEGATIVE);
    }

    @Test
    void create_negativeQuantity_fails() {
        Result<OrderLine> result = OrderLine.create(LATTE, "Latte", new BigDecimal("45.50"), -1);

        assertThat(result.getError()).isEqualTo(OrderErrors.ITEM_QUANTITY_CANT_BE_ZERO_OR_NEGATIVE);
    }

    @Test
    void create_negativePrice_fails() {
        Result<OrderLine> result = OrderLine.create(LATTE, "Latte", new BigDecimal("-1"), 1);

        assertThat(result.getError()).isEqualTo(OrderErrors.ITEM_PRICE_CANT_BE_NEGATIVE);
    }

    @Test
    void create_nullPrice_fails() {
        Result<OrderLine> result = OrderLine.create(LATTE, "Latte", null, 1);

        assertThat(result.getError()).isEqualTo(OrderErrors.ITEM_PRICE_CANT_BE_NEGATIVE);
    }

    @Test
    void create_zeroPrice_isAllowed() {
        // a free item (on the house) is still a valid line
        Result<OrderLine> result = OrderLine.create(LATTE, "Latte", BigDecimal.ZERO, 1);

        assertThat(result.isSuccess()).isTrue();
    }
}
