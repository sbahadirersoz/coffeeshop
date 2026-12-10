package com.portfolioproject.orderservice.application.commands.placeorder;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.application.ports.MenuCatalog;
import com.portfolioproject.orderservice.domain.aggregates.OrderAggregate;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.domain.repositories.OrderRepository;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderLine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.failure;
import static com.portfolioproject.commonshared.Abstracts.ResultPattern.Result.success;

@Service
public class PlaceOrderUseCase {
    private final OrderRepository repository;
    private final MenuCatalog menuCatalog;

    public PlaceOrderUseCase(MenuCatalog menuCatalog, OrderRepository repository) {
        this.repository = repository;
        this.menuCatalog = menuCatalog;
    }

    @Transactional
    public Result<PlaceOrderCommandResponse> execute(PlaceOrderCommand cmd) {
        List<OrderLine> lines = new ArrayList<>();
        for (var item : cmd.items()) {
            if (item  == null||item.menuItemId() == null) return failure(OrderErrors.MENU_ITEM_NOT_FOUND);
            var menuitem = menuCatalog.findByID(item.menuItemId());
            if (menuitem.isEmpty()) return failure(OrderErrors.MENU_ITEM_NOT_FOUND);
            Result<OrderLine> orderLineResult = OrderLine.create(item.menuItemId(), menuitem.get().name(), menuitem.get().price(), item.quantity());
            if (orderLineResult.isFailure()) return failure(orderLineResult.getError());
            lines.add(orderLineResult.getValue());
        }
        Result<OrderAggregate> placeOrder = OrderAggregate.place(cmd.tableNo(), cmd.waiterId(), cmd.waiterUsername(), lines);
        if (placeOrder.isFailure()) return failure(placeOrder.getError());
        repository.save(placeOrder.getValue());
        return success(PlaceOrderCommandResponse.fromAgg(placeOrder.getValue()));
    }
}
