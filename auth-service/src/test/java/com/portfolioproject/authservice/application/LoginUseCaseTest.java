package com.portfolioproject.authservice.application;

import com.portfolioproject.authservice.application.commands.login.LoginCommand;
import com.portfolioproject.authservice.application.commands.login.LoginCommandResponse;
import com.portfolioproject.authservice.application.commands.login.LoginCommandUseCase;
import com.portfolioproject.authservice.application.ports.PasswordHasher;
import com.portfolioproject.authservice.application.ports.TokenIssuer;
import com.portfolioproject.authservice.domain.aggregates.UserAggregate;
import com.portfolioproject.authservice.domain.errors.AuthErrors;
import com.portfolioproject.authservice.domain.repositories.SecurityUserRepository;
import com.portfolioproject.authservice.domain.valueobjects.user.UserID;
import com.portfolioproject.authservice.domain.valueobjects.user.UserStatus;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.Password;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.RoleType;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.Username;
import com.portfolioproject.commonshared.Abstracts.ResultPattern.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

// Contract: new LoginCommandUseCase(PasswordHasher, SecurityUserRepository, TokenIssuer)
//           Result<LoginCommandResponse> execute(LoginCommand(username, rawPassword))
// TokenIssuer: LoginCommandResponse issue(UserAggregate user)   (the issuer owns the TTL, so it fills expInSec)
// Every failure is the SAME AuthErrors.BAD_CREDENTIALS (code "Auth.Credentials.BadCredentials"): a caller must not
// learn whether the username exists, is malformed, or is inactive.
@ExtendWith(MockitoExtension.class)
class LoginUseCaseTest {

    private static final PasswordHasher FAKE_HASHER = new PasswordHasher() {
        @Override
        public String hash(String rawPassword) {
            return "hashed:" + rawPassword;
        }

        @Override
        public boolean matches(String rawPassword, String hash) {
            return hash.equals("hashed:" + rawPassword);
        }
    };

    private static final TokenIssuer FAKE_ISSUER =
            user -> new LoginCommandResponse("token-for-" + user.getUsername().getValue(), 900L);

    @Mock
    private SecurityUserRepository repository;

    private LoginCommandUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new LoginCommandUseCase(FAKE_HASHER, repository, FAKE_ISSUER);
    }

    private static Username name(String value) {
        return Username.create(value).getValue();
    }

    private static UserAggregate storedUser(UserStatus status) {
        return UserAggregate.reconstitute(
                UserID.create(), name("waiter01"),
                Password.fromHash("hashed:secret123"), status, Set.of(RoleType.WAITER));
    }

    private void givenStored(UserStatus status) {
        when(repository.findByUsername(name("waiter01"))).thenReturn(Optional.of(storedUser(status)));
    }

    @Test
    void badCredentials_hasAgreedCode() {
        assertThat(AuthErrors.BAD_CREDENTIALS.code()).isEqualTo("Auth.Credentials.BadCredentials");
    }

    @Test
    void correctPassword_returnsIssuedToken() {
        givenStored(UserStatus.ACTIVE);

        Result<LoginCommandResponse> result = useCase.execute(new LoginCommand("waiter01", "secret123"));

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getValue().accessToken()).isEqualTo("token-for-waiter01");
        assertThat(result.getValue().expInSec()).isEqualTo(900);
    }

    @Test
    void wrongPassword_returnsBadCredentials() {
        givenStored(UserStatus.ACTIVE);

        Result<LoginCommandResponse> result = useCase.execute(new LoginCommand("waiter01", "wrong-pass"));

        assertThat(result.isFailure()).isTrue();
        assertThat(result.getError()).isEqualTo(AuthErrors.BAD_CREDENTIALS);
    }

    @Test
    void unknownUser_returnsSameBadCredentials() {
        // mock returns Optional.empty() for any unstubbed findByUsername
        Result<LoginCommandResponse> result = useCase.execute(new LoginCommand("nobody01", "secret123"));

        assertThat(result.getError()).isEqualTo(AuthErrors.BAD_CREDENTIALS);
    }

    @Test
    void malformedUsername_returnsBadCredentials_notAValidationError() {
        Result<LoginCommandResponse> result = useCase.execute(new LoginCommand("ab", "secret123"));

        assertThat(result.getError()).isEqualTo(AuthErrors.BAD_CREDENTIALS);
    }

    @Test
    void nullPassword_returnsBadCredentials() {
        givenStored(UserStatus.ACTIVE);

        Result<LoginCommandResponse> result = useCase.execute(new LoginCommand("waiter01", null));

        assertThat(result.getError()).isEqualTo(AuthErrors.BAD_CREDENTIALS);
    }

    @Test
    void inactiveUser_returnsBadCredentials_evenWithCorrectPassword() {
        givenStored(UserStatus.INACTIVE);

        Result<LoginCommandResponse> result = useCase.execute(new LoginCommand("waiter01", "secret123"));

        assertThat(result.getError()).isEqualTo(AuthErrors.BAD_CREDENTIALS);
    }

    @Test
    void usernameWithCapitalsAndSpaces_logsIn() {
        givenStored(UserStatus.ACTIVE);

        Result<LoginCommandResponse> result = useCase.execute(new LoginCommand(" WAITER01 ", "secret123"));

        assertThat(result.isSuccess()).isTrue();
    }
}
