package com.portfolioproject.authservice.application.commands.login;

import com.portfolioproject.authservice.application.ports.PasswordHasher;
import com.portfolioproject.authservice.application.ports.TokenIssuer;
import com.portfolioproject.authservice.domain.errors.AuthErrors;
import com.portfolioproject.authservice.domain.repositories.SecurityUserRepository;
import com.portfolioproject.authservice.domain.valueobjects.user.UserStatus;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.Username;
import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import com.sun.net.httpserver.Authenticator;
import org.springframework.stereotype.Service;

@Service
public class LoginCommandUseCase {
 private final PasswordHasher  _hasher;
 private final SecurityUserRepository repo;
 private final TokenIssuer issuer;


    public LoginCommandUseCase(PasswordHasher hasher, SecurityUserRepository repo, TokenIssuer issuer) {
        _hasher = hasher;
        this.repo = repo;
        this.issuer = issuer;
    }

    public Result<LoginCommandResponse> execute(LoginCommand  cmd)
    {
        var  usernameResult = Username.create(cmd.username());
        if (usernameResult.isFailure())  return Result.failure(AuthErrors.BAD_CREDENTIALS);
        var  found = repo.findByUsername(usernameResult.getValue());
        if (found.isEmpty()) return Result.failure(AuthErrors.BAD_CREDENTIALS);
        var user = found.get();

        if (cmd.password() == null ||  !_hasher.matches(cmd.password(), user.getPassword().getHashedPassword()) )   return Result.failure(AuthErrors.BAD_CREDENTIALS);

        if (user.getStatus() !=  UserStatus.ACTIVE) return Result.failure(AuthErrors.BAD_CREDENTIALS);
        return Result.success(issuer.issue(user));
    }
}
