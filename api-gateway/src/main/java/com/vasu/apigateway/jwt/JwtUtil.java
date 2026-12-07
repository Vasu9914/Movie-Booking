package com.vasu.apigateway.jwt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * JWT utility for the API Gateway.
 * Validates user JWTs sent to the gateway.
 */
@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.internal-private-key-base64}")
    private String internalPrivateKeyBase64;

    private SecretKey getSigningKey() {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * Validates a user-facing JWT token and returns the claims.
     */
    public Claims validateUserToken(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String createDownstreamUserToken(Claims userClaims) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer("api-gateway")
                .subject(userClaims.getSubject())
                .claim("email", userClaims.get("email", String.class))
                .claim("role", userClaims.get("role", String.class))
                .claim("principal_type", "user")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .signWith(getInternalPrivateKey())
                .compact();
    }

    public String createServiceToken(String serviceName) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer("api-gateway")
                .subject(serviceName)
                .claim("principal_type", "service")
                .claim("role", "SERVICE")
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(120)))
                .signWith(getInternalPrivateKey())
                .compact();
    }

    private PrivateKey getInternalPrivateKey() {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(internalPrivateKeyBase64);
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
        } catch (Exception e) {
            throw new IllegalStateException("Gateway internal JWT private key is not configured correctly", e);
        }
    }

}
