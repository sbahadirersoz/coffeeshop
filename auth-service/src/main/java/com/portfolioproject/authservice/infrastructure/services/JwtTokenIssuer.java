package com.portfolioproject.authservice.infrastructure.services;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.portfolioproject.authservice.application.commands.login.LoginCommandResponse;
import com.portfolioproject.authservice.application.ports.TokenIssuer;
import com.portfolioproject.authservice.domain.aggregates.UserAggregate;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;

import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Component
public class JwtTokenIssuer implements TokenIssuer
{
    private  static final  String ISSUER =  "coffeeshop-auth";
    private static final Duration TTL =  Duration.ofSeconds(900);
    private final JwtEncoder encoder;

    public JwtTokenIssuer(KeyPair pair)
    {
        RSAKey rsaKey = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .privateKey(pair.getPrivate())
                .build();
        JWKSource<SecurityContext> source = new ImmutableJWKSet<>(new JWKSet(rsaKey));
        this.encoder = new NimbusJwtEncoder(source);
    }
    @Override
    public LoginCommandResponse issue(UserAggregate agg)
    {
        Instant  now = Instant.now();
        JwtClaimsSet claim = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(agg.getId().getUserID().toString())
                .issuedAt(now)
                .expiresAt(now.plus(TTL))
                .claim("username", agg.getUsername().getValue())
                .claim("permissions", List.copyOf(agg.permissionNames()))
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        String tokenValue = encoder.encode(JwtEncoderParameters.from(header, claim)).getTokenValue();
        return new LoginCommandResponse(tokenValue,TTL.getSeconds());

    }
}
