package com.portfolioproject.authservice.application.ports;

import com.portfolioproject.authservice.application.commands.login.LoginCommandResponse;
import com.portfolioproject.authservice.domain.aggregates.UserAggregate;

public interface TokenIssuer
{
    LoginCommandResponse issue(UserAggregate agg);
}
