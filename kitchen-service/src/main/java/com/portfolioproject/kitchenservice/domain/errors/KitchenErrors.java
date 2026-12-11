package com.portfolioproject.kitchenservice.domain.errors;

import com.portfolioproject.commonshared.Abstracts.ResultPattern.ErrorDetails;

public class KitchenErrors
{

    private KitchenErrors() {
    }
    public static final ErrorDetails TICKET_NOT_FOUND = new ErrorDetails("Ticket not found","Kitchen.Ticket.NotFound");
    public static final ErrorDetails INVALID_STATUS_TRANSITION = new ErrorDetails("Invalid status transition","Kitchen.Ticket.Status.Invalid");

}
