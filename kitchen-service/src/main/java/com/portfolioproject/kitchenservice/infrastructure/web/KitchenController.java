package com.portfolioproject.kitchenservice.infrastructure.web;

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

    public KitchenController(
            OpenTicketsQueryUseCase openTicketsUseCase,
            StartTicketUseCase startTicketUseCase,
            MarkTicketReadyUseCase readyTicketUseCase,
            ErrorMapping errorMapping) {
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
