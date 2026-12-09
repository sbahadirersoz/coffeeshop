package com.portfolioproject.orderservice.infrastructure.web;

import com.portfolioproject.orderservice.application.commands.cancelorder.CancelOrderCommand;
import com.portfolioproject.orderservice.application.commands.cancelorder.CancelOrderUseCase;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderCommand;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderUseCase;
import com.portfolioproject.orderservice.application.queries.getorder.GetOrderQuery;
import com.portfolioproject.orderservice.application.queries.getorder.GetOrderQueryUseCase;
import com.portfolioproject.orderservice.infrastructure.web.requests.placeorder.PlaceOrderRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final PlaceOrderUseCase placeOrderUseCase;
    private final CancelOrderUseCase cancelOrderUseCase;
    private final GetOrderQueryUseCase getOrderQueryUseCase;
    private final ErrorMapping errorMapping;

    public OrderController(PlaceOrderUseCase placeOrderUseCase, CancelOrderUseCase cancelOrderUseCase,
                           GetOrderQueryUseCase getOrderQueryUseCase, ErrorMapping errorMapping) {
        this.placeOrderUseCase = placeOrderUseCase;
        this.cancelOrderUseCase = cancelOrderUseCase;
        this.getOrderQueryUseCase = getOrderQueryUseCase;
        this.errorMapping = errorMapping;
    }

    @PostMapping
    public ResponseEntity<?> place(@Valid @RequestBody PlaceOrderRequest request, @AuthenticationPrincipal Jwt jwt) {
        String id = jwt.getSubject();
        String waiterUsername = jwt.getClaimAsString("username");

        PlaceOrderCommand cmd = request.toCommand(UUID.fromString(id),waiterUsername);

        var result = placeOrderUseCase.execute(cmd);
        if (result.isFailure()) return errorMapping.toResponse(result.getError());
        return ResponseEntity.status(HttpStatus.CREATED).body(result.getValue());
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<?> cancel(@PathVariable UUID id) {
        var result = cancelOrderUseCase.execute(new CancelOrderCommand(id));
        if (result.isFailure()) return errorMapping.toResponse(result.getError());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(@PathVariable UUID id) {
        var result = getOrderQueryUseCase.execute(new GetOrderQuery(id));
        if (result.isFailure()) return errorMapping.toResponse(result.getError());
        return ResponseEntity.ok(result.getValue());
    }
}
