package com.portfolioproject.kitchenservice.infrastructure.web;


// Contract (new types the code must add, all in kitchen-service):
//   infrastructure/web/KitchenController: @RestController under /api/v1/kitchen/tickets
//       GET  /api/v1/kitchen/tickets             (kitchen:view)          -> 200 + List<OpenTicketResponse>
//       POST /api/v1/kitchen/tickets/{id}/start  (kitchen:update-status) -> 204
//       POST /api/v1/kitchen/tickets/{id}/ready  (kitchen:update-status) -> 204
//   infrastructure/web/ErrorMapping: Result errors -> ProblemDetail with a "code" property
//       Kitchen.Ticket.NotFound -> 404, Kitchen.Ticket.Status.Invalid -> 409
//       OptimisticLockingFailureException -> 409, code "Kitchen.ConcurrentUpdate"
//   infrastructure/config/SecurityConfig: same shape as order-service's

import com.portfolioproject.kitchenservice.application.commands.cancelticket.CancelTicketUseCase;
import com.portfolioproject.kitchenservice.application.commands.createticket.CreateTicketUseCase;
import com.portfolioproject.kitchenservice.application.commands.markticketready.MarkTicketReadyCommand;
import com.portfolioproject.kitchenservice.application.commands.markticketready.MarkTicketReadyUseCase;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketCommand;
import com.portfolioproject.kitchenservice.application.commands.startticket.StartTicketUseCase;
import com.portfolioproject.kitchenservice.application.queries.opentickets.OpenTicketResponse;
import com.portfolioproject.kitchenservice.application.queries.opentickets.OpenTicketsQueryUseCase;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/kitchen/tickets")
public class KitchenController {

    private final OpenTicketsQueryUseCase openTicketsUseCase;
    private final StartTicketUseCase startTicketUseCase;
    private final MarkTicketReadyUseCase readyTicketUseCase;
    private final ErrorMapping errorMapping;

    public KitchenController( OpenTicketsQueryUseCase openTicketsUseCase, StartTicketUseCase startTicketUseCase, MarkTicketReadyUseCase readyTicketUseCase, ErrorMapping errorMapping) {
        this.openTicketsUseCase = openTicketsUseCase;
        this.startTicketUseCase = startTicketUseCase;
        this.readyTicketUseCase = readyTicketUseCase;
        this.errorMapping = errorMapping;
    }


    @GetMapping()
    public List<OpenTicketResponse> get() {
        return openTicketsUseCase.execute();
    }

    @PostMapping("/{id}/start")
    public ResponseEntity<?> start(@PathVariable UUID id) {
        var result = startTicketUseCase.execute(new StartTicketCommand(id));
        if (result.isFailure()) return errorMapping.toResponse(result.getError());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/ready")
    public ResponseEntity<?> ready(@PathVariable UUID id) {
        var result = readyTicketUseCase.execute(new MarkTicketReadyCommand(id));
        if (result.isFailure()) return errorMapping.toResponse(result.getError());
        return ResponseEntity.noContent().build();
    }

}
