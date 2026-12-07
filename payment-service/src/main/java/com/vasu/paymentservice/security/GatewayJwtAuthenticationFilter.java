package com.vasu.paymentservice.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

@Component
public class GatewayJwtAuthenticationFilter extends OncePerRequestFilter {

    @Value("${jwt.internal-public-key-base64}")
    private String publicKeyBase64;

    private PublicKey publicKey;

    @PostConstruct
    void initializeKey() {
        try {
            byte[] keyBytes = Base64.getDecoder().decode(publicKeyBase64);
            publicKey = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(keyBytes));
        } catch (Exception e) {
            throw new IllegalStateException("Gateway internal JWT public key is not configured correctly", e);
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return "OPTIONS".equalsIgnoreCase(request.getMethod())
                || path.startsWith("/actuator/")
                || path.startsWith("/v3/api-docs/")
                || path.startsWith("/swagger-ui/")
                || "/swagger-ui.html".equals(path)
                || path.equals("/api/payments/webhooks/razorpay");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            unauthorized(response);
            return;
        }

        try {
            Claims claims = Jwts.parser()
                    .verifyWith(publicKey)
                    .requireIssuer("api-gateway")
                    .build()
                    .parseSignedClaims(header.substring(7))
                    .getPayload();

            String principalType = claims.get("principal_type", String.class);
            if (!"user".equals(principalType) && !"service".equals(principalType)) {
                unauthorized(response);
                return;
            }

            String userId = "user".equals(principalType) ? claims.getSubject() : null;
            String email = "user".equals(principalType) ? claims.get("email", String.class) : null;
            chain.doFilter(new ClaimHeadersRequestWrapper(request, userId, email), response);
        } catch (Exception e) {
            unauthorized(response);
        }
    }

    private void unauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"status\":401,\"message\":\"Missing or invalid gateway token\"}");
    }

    private static class ClaimHeadersRequestWrapper extends HttpServletRequestWrapper {
        private final String userId;
        private final String email;

        ClaimHeadersRequestWrapper(HttpServletRequest request, String userId, String email) {
            super(request);
            this.userId = userId;
            this.email = email;
        }

        @Override
        public String getHeader(String name) {
            if ("X-User-Id".equalsIgnoreCase(name)) return userId;
            if ("X-User-Email".equalsIgnoreCase(name)) return email;
            return super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            String value = getHeader(name);
            if (value == null) return Collections.emptyEnumeration();
            return Collections.enumeration(List.of(value));
        }
    }
}
