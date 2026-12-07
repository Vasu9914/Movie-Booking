package com.vasu.bookingservice.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class GatewayServiceTokenProvider {

    private final RestTemplate tokenClient = new RestTemplate();

    @Value("${gateway.url}")
    private String gatewayUrl;

    @Value("${service.auth.secret}")
    private String serviceAuthSecret;

    @Value("${spring.application.name}")
    private String serviceName;

    private String cachedToken;
    private long expiresAtMillis;

    public synchronized String getToken() {
        if (cachedToken != null && System.currentTimeMillis() < expiresAtMillis) {
            return cachedToken;
        }

        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Service-Name", serviceName);
        headers.set("X-Service-Secret", serviceAuthSecret);
        HttpEntity<Void> request = new HttpEntity<>(headers);
        String token = tokenClient.postForObject(gatewayUrl + "/internal/token", request, String.class);
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("API gateway returned an empty service token");
        }

        cachedToken = token.trim();
        expiresAtMillis = System.currentTimeMillis() + 90_000;
        return cachedToken;
    }
}
