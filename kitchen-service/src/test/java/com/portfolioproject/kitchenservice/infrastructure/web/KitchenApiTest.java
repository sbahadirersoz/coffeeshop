package com.portfolioproject.kitchenservice.infrastructure.web;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.portfolioproject.kitchenservice.application.commands.markticketready.MarkTicketReadyCommand;
import com.portfolioproject.kitchenservice.application.commands.markticketready.MarkTicketReadyUseCase;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketUseCase;
import com.portfolioproject.kitchenservice.application.queries.opentickets.OpenTicketResponse;
import com.portfolioproject.kitchenservice.application.queries.opentickets.OpenTicketsQueryUseCase;
import com.portfolioproject.kitchenservice.domain.errors.KitchenErrors;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;
import com.portfolioproject.kitchenservice.domain.valueobjects.TicketStatus;
import com.portfolioproject.kitchenservice.infrastructure.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Contract (new types the code must add, all in kitchen-service):
//   infrastructure/web/KitchenController: @RestController under /api/v1/kitchen/tickets
//       GET  /api/v1/kitchen/tickets             (kitchen:view)          -> 200 + List<OpenTicketResponse>
//       POST /api/v1/kitchen/tickets/{id}/start  (kitchen:update-status) -> 204
//       POST /api/v1/kitchen/tickets/{id}/ready  (kitchen:update-status) -> 204
//   infrastructure/web/ErrorMapping: Result errors -> ProblemDetail with a "code" property
//       Kitchen.Ticket.NotFound -> 404, Kitchen.Ticket.Status.Invalid -> 409
//       OptimisticLockingFailureException -> 409, code "Kitchen.ConcurrentUpdate"
//   infrastructure/config/SecurityConfig: same shape as order-service's
// Web layer only: use cases are mocked, the token is faked with jwt(), no auth-service and no Docker.
@WebMvcTest(KitchenController.class)
@Import({SecurityConfig.class, ErrorMapping.class})
class KitchenApiTest {

    private static final UUID ORDER_ID = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private OpenTicketsQueryUseCase openTickets;
    @MockitoBean
    private StartTicketUseCase startTicket;
    @MockitoBean
    private MarkTicketReadyUseCase markReady;
    // jwt() skips decoding, but the resource server still needs a decoder bean to start
    @MockitoBean
    private JwtDecoder jwtDecoder;

    private static JwtRequestPostProcessor kitchen() {
        return jwt().authorities(new SimpleGrantedAuthority("kitchen:view"),
                new SimpleGrantedAuthority("kitchen:update-status"));
    }

    // a waiter may look at the kitchen, but not change it
    private static JwtRequestPostProcessor waiter() {
        return jwt().authorities(new SimpleGrantedAuthority("order:create"),
                new SimpleGrantedAuthority("kitchen:view"));
    }

    // --- GET /api/v1/kitchen/tickets ---

    @Test
    void list_kitchenToken_200WithTickets() throws Exception {
        when(openTickets.execute()).thenReturn(List.of(new OpenTicketResponse(
                ORDER_ID, 5, TicketStatus.NEW, List.of(new TicketLine("Espresso", 2)),
                Instant.parse("2026-12-22T10:00:00Z"))));

        mvc.perform(get("/api/v1/kitchen/tickets").with(kitchen()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderId").value(ORDER_ID.toString()))
                .andExpect(jsonPath("$[0].tableNo").value(5))
                .andExpect(jsonPath("$[0].status").value("NEW"))
                .andExpect(jsonPath("$[0].lines[0].name").value("Espresso"))
                .andExpect(jsonPath("$[0].lines[0].quantity").value(2));
    }

    @Test
    void list_noToken_401() throws Exception {
        mvc.perform(get("/api/v1/kitchen/tickets"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void list_tokenWithoutKitchenView_403() throws Exception {
        mvc.perform(get("/api/v1/kitchen/tickets")
                        .with(jwt().authorities(new SimpleGrantedAuthority("order:create"))))
                .andExpect(status().isForbidden());

        verify(openTickets, never()).execute();
    }

    // --- POST /api/v1/kitchen/tickets/{id}/start ---

    @Test
    void start_kitchenToken_204() throws Exception {
        when(startTicket.execute(new StartTicketCommand(ORDER_ID))).thenReturn(Result.success());

        mvc.perform(post("/api/v1/kitchen/tickets/{id}/start", ORDER_ID).with(kitchen()))
                .andExpect(status().isNoContent());

        verify(startTicket).execute(new StartTicketCommand(ORDER_ID));
    }

    @Test
    void start_waiterToken_403() throws Exception {
        mvc.perform(post("/api/v1/kitchen/tickets/{id}/start", ORDER_ID).with(waiter()))
                .andExpect(status().isForbidden());

        verify(startTicket, never()).execute(any());
    }

    @Test
    void start_unknown_404WithCode() throws Exception {
        when(startTicket.execute(any())).thenReturn(Result.failure(KitchenErrors.TICKET_NOT_FOUND));

        mvc.perform(post("/api/v1/kitchen/tickets/{id}/start", ORDER_ID).with(kitchen()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("Kitchen.Ticket.NotFound"));
    }

    @Test
    void start_invalidTransition_409WithCode() throws Exception {
        when(startTicket.execute(any())).thenReturn(Result.failure(KitchenErrors.INVALID_STATUS_TRANSITION));

        mvc.perform(post("/api/v1/kitchen/tickets/{id}/start", ORDER_ID).with(kitchen()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Kitchen.Ticket.Status.Invalid"));
    }

    // --- POST /api/v1/kitchen/tickets/{id}/ready ---

    @Test
    void ready_concurrentUpdate_409WithCode() throws Exception {
        when(markReady.execute(new MarkTicketReadyCommand(ORDER_ID)))
                .thenThrow(new OptimisticLockingFailureException("version changed"));

        mvc.perform(post("/api/v1/kitchen/tickets/{id}/ready", ORDER_ID).with(kitchen()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("Kitchen.ConcurrentUpdate"));
    }
}
