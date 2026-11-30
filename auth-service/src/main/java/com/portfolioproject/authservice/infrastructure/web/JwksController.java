package com.portfolioproject.authservice.infrastructure.web;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;
import java.util.Map;

// Publishes the public half of the signing key so other services can verify our tokens.
@RestController
public class JwksController {

    private final Map<String, Object> jwks;

    public JwksController(KeyPair keyPair) {
        // public key only: no .privateKey(...), so "d" never leaves this service
        RSAKey publicOnly = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic()).build();
        this.jwks = new JWKSet(publicOnly).toJSONObject();
    }

    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return jwks;
    }
}
