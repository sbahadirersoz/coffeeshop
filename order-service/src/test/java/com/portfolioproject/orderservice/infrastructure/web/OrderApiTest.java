package com.portfolioproject.orderservice.infrastructure.web;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.orderservice.application.commands.cancelorder.CancelOrderCommand;
import com.portfolioproject.orderservice.application.commands.cancelorder.CancelOrderUseCase;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderCommand;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderCommandResponse;
import com.portfolioproject.orderservice.application.commands.placeorder.PlaceOrderUseCase;
import com.portfolioproject.orderservice.application.queries.getorder.GetOrderQuery;
import com.portfolioproject.orderservice.application.queries.getorder.GetOrderQueryResponse;
import com.portfolioproject.orderservice.application.queries.getorder.GetOrderQueryUseCase;
import com.portfolioproject.orderservice.domain.error.OrderErrors;
import com.portfolioproject.orderservice.domain.valueobjects.order.OrderStatus;
import com.portfolioproject.orderservice.infrastructure.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contract (new types the code must add, all in order-service):
//   infrastructure/web/OrderController: @RestController under /api/v1/orders
//       POST /api/v1/orders              (order:create)  -> 201 + PlaceOrderCommandResponse
//       POST /api/v1/orders/{id}/cancel  (order:cancel)  -> 204
//       GET  /api/v1/orders/{id}         (any signed-in) -> 200 + GetOrderQueryResponse
//   infrastructure/web/PlaceOrderRequest: record (int tableNo, @NotEmpty List<PlaceOrderCommand.Item> items)
//       waiterId and waiterUsername come from the token (sub, "username" claim), never from the body.
//   infrastructure/web/ErrorMapping: Result errors -> ProblemDetail with a "code" property
//       Order.NotFound -> 404, Order.Status.Invalid -> 409, anything else -> 400
//       OptimisticLockingFailureException -> 409, code "Order.ConcurrentUpdate"
//   infrastructure/config/SecurityConfig: stateless resource server, "permissions" claim as authorities (no prefix)
// Web layer only: use cases are mocked, the token is faked with jwt(), no auth-service and no Docker.
@WebMvcTest(OrderController.class)
@Import({SecurityConfig.class, ErrorMapping.class})
class OrderApiTest {

    private static final UUID WAITER_ID = UUID.randomUUID();
    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final UUID ESPRESSO = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PlaceOrderUseCase placeOrder;
    @MockitoBean
    private CancelOrderUseCase cancelOrder;
    @MockitoBean
    private GetOrderQueryUseCase getOrder;
    // jwt() skips decoding, but the resource server still needs a decoder bean to start
    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static JwtRequestPostProcessor waiter() {
        return jwt().jwt(j -> j.subject(WAITER_ID.toString()).claim("username", "waiter01"))
                .authorities(new SimpleGrantedAuthority("order:create"),
                        new SimpleGrantedAuthority("order:cancel"),
                        new SimpleGrantedAuthority("kitchen:view"));
    }

    private static JwtRequestPostProcessor kitchen() {
        return jwt().jwt(j -> j.subject(UUID.randomUUID().toString()).claim("username", "kitchen01"))
                .authorities(new SimpleGrantedAuthority("kitchen:view"),
                        new SimpleGrantedAuthority("kitchen:update-status"));
    }

    // the client also sends waiterId and waiterUsername: both must be ignored
    private static final String PLACE_BODY = """
            {"tableNo": 5,
             "waiterId": "%s",
             "waiterUsername": "someoneElse",
             "items": [{"menuItemId": "%s", "quantity": 2}]}
            """.formatted(UUID.randomUUID(), ESPRESSO);

    // --- POST /api/v1/orders ---

    @Test
    void place_waiter_returns201WithIdStatusTotal() throws Exception {
        when(placeOrder.execute(any())).thenReturn(Result.success(
                new PlaceOrderCommandResponse(ORDER_ID, OrderStatus.PLACED, new BigDecimal("120.00"))));

        mvc.perform(post("/api/v1/orders").with(waiter())
                        .contentType(MediaType.APPLICATION_JSON).content(PLACE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.total").value(120.00));
    }

    @Test
    void place_takesWaiterFromToken_andTableAndItemsFromBody() throws Exception {
        when(placeOrder.execute(any())).thenReturn(Result.success(
                new PlaceOrderCommandResponse(ORDER_ID, OrderStatus.PLACED, new BigDecimal("120.00"))));

        mvc.perform(post("/api/v1/orders").with(waiter())
                .contentType(MediaType.APPLICATION_JSON).content(PLACE_BODY));

        ArgumentCaptor<PlaceOrderCommand> sent = ArgumentCaptor.forClass(PlaceOrderCommand.class);
        verify(placeOrder).execute(sent.capture());
        assertThat(sent.getValue().waiterId()).isEqualTo(WAITER_ID);
        assertThat(sent.getValue().waiterUsername()).isEqualTo("waiter01");
        assertThat(sent.getValue().tableNo()).isEqualTo(5);
        assertThat(sent.getValue().items()).containsExactly(new PlaceOrderCommand.Item(ESPRESSO, 2));
    }

    @Test
    void place_kitchenToken_returns403_doesNotPlace() throws Exception {
        mvc.perform(post("/api/v1/orders").with(kitchen())
                        .contentType(MediaType.APPLICATION_JSON).content(PLACE_BODY))
                .andExpect(status().isForbidden());

        verify(placeOrder, never()).execute(any());
    }

    @Test
    void place_noToken_returns401() throws Exception {
        mvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON).content(PLACE_BODY))
                .andExpect(status().isUnauthorized());

        verify(placeOrder, never()).execute(any());
    }

    @Test
    void place_emptyItems_returns400_doesNotPlace() throws Exception {
        mvc.perform(post("/api/v1/orders").with(waiter())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"tableNo": 5, "items": []}
                                """))
                .andExpect(status().isBadRequest());

        verify(placeOrder, never()).execute(any());
    }

    @Test
    void place_unknownMenuItem_returns400WithCode() throws Exception {
        when(placeOrder.execute(any())).thenReturn(Result.failure(OrderErrors.MENU_ITEM_NOT_FOUND));

        mvc.perform(post("/api/v1/orders").with(waiter())
                        .contentType(MediaType.APPLICATION_JSON).content(PLACE_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("Order.Menu.Item.NotFound"));
    }

    // --- POST /api/v1/orders/{id}/cancel ---

    @Test
    void cancel_waiter_returns204_forThePathId() throws Exception {
        when(cancelOrder.execute(any())).thenReturn(Result.success());

        mvc.perform(post("/api/v1/orders/{id}/cancel", ORDER_ID).with(waiter()))
                .andExpect(status().isNoContent());

        verify(cancelOrder).execute(new CancelOrderCommand(ORDER_ID));
    }

    @Test
    void cancel_kitchenToken_returns403() throws Exception {
        mvc.perform(post("/api/v1/orders/{id}/cancel", ORDER_ID).with(kitchen()))
                .andExpect(status().isForbidden());

        verify(cancelOrder, never()).execute(any());
    }

    @Test
    void cancel_orderInKitchen_returns409WithCode() throws Exception {
        when(cancelOrder.execute(any())).thenReturn(Result.failure(OrderErrors.INVALID_STATUS_TRANSITION));

        mvc.perform(post("/api/v1/orders/{id}/cancel", ORDER_ID).with(waiter()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Order.Status.Invalid"));
    }

    @Test
    void cancel_changedByAnotherRequest_returns409() throws Exception {
        when(cancelOrder.execute(any())).thenThrow(new OptimisticLockingFailureException("version changed"));

        mvc.perform(post("/api/v1/orders/{id}/cancel", ORDER_ID).with(waiter()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Order.ConcurrentUpdate"));
    }

    // --- GET /api/v1/orders/{id} ---

    @Test
    void get_anySignedInUser_returns200WithOrder() throws Exception {
        when(getOrder.execute(new GetOrderQuery(ORDER_ID))).thenReturn(Result.success(new GetOrderQueryResponse(
                ORDER_ID, 5, "waiter01", OrderStatus.PLACED,
                List.of(new GetOrderQueryResponse.Line(ESPRESSO, "Espresso", new BigDecimal("60.00"), 2)),
                new BigDecimal("120.00"))));

        mvc.perform(get("/api/v1/orders/{id}", ORDER_ID).with(kitchen()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$.tableNo").value(5))
                .andExpect(jsonPath("$.lines[0].name").value("Espresso"))
                .andExpect(jsonPath("$.total").value(120.00));
    }

    @Test
    void get_unknownOrder_returns404WithCode() throws Exception {
        when(getOrder.execute(any())).thenReturn(Result.failure(OrderErrors.ORDER_NOT_FOUND));

        mvc.perform(get("/api/v1/orders/{id}", ORDER_ID).with(waiter()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("Order.NotFound"));
    }

    @Test
    void get_noToken_returns401() throws Exception {
        mvc.perform(get("/api/v1/orders/{id}", ORDER_ID))
                .andExpect(status().isUnauthorized());
    }
}
