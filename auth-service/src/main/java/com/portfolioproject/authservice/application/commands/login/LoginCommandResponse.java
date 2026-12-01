package com.portfolioproject.authservice.application.commands.login;

public record LoginCommandResponse(String accessToken,Long expInSec) {
}
