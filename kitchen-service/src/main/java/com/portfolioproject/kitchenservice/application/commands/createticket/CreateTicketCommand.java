package com.portfolioproject.kitchenservice.application.commands.createticket;

import com.portfolioproject.kitchenservice.domain.valueobjects.TicketLine;

import java.util.List;
import java.util.UUID;

public record CreateTicketCommand(UUID orderId, int  tableNo, List<TicketLine> lines) {
}
