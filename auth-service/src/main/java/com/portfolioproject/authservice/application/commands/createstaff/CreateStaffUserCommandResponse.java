package com.portfolioproject.authservice.application.commands.createstaff;

import com.portfolioproject.authservice.domain.aggregates.UserAggregate;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.RoleType;

import java.util.Set;
import java.util.UUID;

public record CreateStaffUserCommandResponse(UUID id, String username , Set<RoleType> roles)
{
    public static CreateStaffUserCommandResponse  from(UserAggregate agg)
    {
        return new CreateStaffUserCommandResponse(agg.getId().getUserID(),agg.getUsername().getValue(),agg.getRoles());
    }
}
