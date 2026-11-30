package com.portfolioproject.authservice.infrastructure;

import com.portfolioproject.authservice.application.commands.login.LoginCommandResponse;
import com.portfolioproject.authservice.domain.aggregates.UserAggregate;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.Password;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.RoleType;
import com.portfolioproject.authservice.domain.valueobjects.user.credentials.Username;
import com.portfolioproject.authservice.infrastructure.services.JwtTokenIssuer;
import com.portfolioproject.authservice.infrastructure.config.RsaKeyConfig;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Contract: new JwtTokenIssuer(KeyPair keyPair) implements TokenIssuer
//           LoginCommandResponse issue(UserAggregate user) -> RS256 JWT, valid 900 s
// Claims: sub = user id (UUID string), username, permissions (list of strings), iss = "coffeeshop-auth".
// new RsaKeyConfig().keyPair() -> fresh RSA 2048 KeyPair (the @Bean method).
class JwtTokenIssuerTest {

    private static final KeyPair KEYS = new RsaKeyConfig().keyPair();

    private static final UserAggregate WAITER = UserAggregate.create(
            Username.create("waiter01").getValue(), Password.fromHash("hashed:x"), RoleType.WAITER);

    private static Jwt decodeWith(KeyPair keys, String token) {
        return NimbusJwtDecoder.withPublicKey((RSAPublicKey) keys.getPublic()).build().decode(token);
    }

    @Test
    void keyPair_isRsa2048() {
        assertThat(((RSAPublicKey) KEYS.getPublic()).getModulus().bitLength()).isEqualTo(2048);
    }

    @Test
    void token_hasSubUsernamePermissionsIssuer_signedRs256() {
        LoginCommandResponse response = new JwtTokenIssuer(KEYS).issue(WAITER);

        Jwt jwt = decodeWith(KEYS, response.accessToken());

        assertThat(jwt.getHeaders().get("alg")).isEqualTo("RS256");
        assertThat(jwt.getSubject()).isEqualTo(WAITER.getId().getUserID().toString());
        assertThat(jwt.getClaimAsString("username")).isEqualTo("waiter01");
        assertThat(jwt.getClaimAsStringList("permissions"))
                .containsExactlyInAnyOrder("order:create", "order:cancel", "kitchen:view");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("coffeeshop-auth");
    }

    @Test
    void token_expiresAt_issuedAtPlus900_andResponseSays900() {
        LoginCommandResponse response = new JwtTokenIssuer(KEYS).issue(WAITER);

        Jwt jwt = decodeWith(KEYS, response.accessToken());

        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofSeconds(900));
        assertThat(response.expInSec()).isEqualTo(900);
    }

    @Test
    void token_fromOtherKey_isRejected() {
        KeyPair otherKeys = new RsaKeyConfig().keyPair();
        String foreignToken = new JwtTokenIssuer(otherKeys).issue(WAITER).accessToken();

        assertThatThrownBy(() -> decodeWith(KEYS, foreignToken)).isInstanceOf(JwtException.class);
    }
}
