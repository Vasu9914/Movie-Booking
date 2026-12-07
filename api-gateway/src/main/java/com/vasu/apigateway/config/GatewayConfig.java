package com.vasu.apigateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * API Gateway configuration.
 * Defines routes to downstream microservices and configures security.
 */
@Configuration
public class GatewayConfig {

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                // Booking routes sharing /api/shows with the movie service must match first
                .route("booking-show-seats", r -> r
                        .path("/api/shows/*/seats")
                        .uri("http://booking-service:8083"))
                .route("booking-show-holds", r -> r
                        .path("/api/shows/*/holds")
                        .uri("http://booking-service:8083"))

                // User Service routes
                .route("user-service", r -> r
                        .path("/api/auth/**", "/api/users/**")
                        .uri("http://user-service:8081"))
                
                // Movie Service routes
                .route("movie-service", r -> r
                        .path("/api/movies/**", "/api/theatres/**", "/api/screens/**", "/api/shows/**")
                        .uri("http://movie-service:8082"))
                
                // Booking Service routes
                .route("booking-service", r -> r
                        .path("/api/bookings/**", "/api/admin/**")
                        .uri("http://booking-service:8083"))
                
                // Payment Service routes
                .route("payment-service", r -> r
                        .path("/api/payments/**", "/api/refunds/**")
                        .uri("http://payment-service:8084"))
                
                // Notification Service routes
                .route("notification-service", r -> r
                        .path("/api/notifications/**")
                        .uri("http://notification-service:8085"))
                .build();
    }

    @Bean
    public SecurityWebFilterChain securityFilterChain(ServerHttpSecurity http) {
        http
                .csrf(csrf -> csrf.disable())
                .authorizeExchange(exchange -> exchange
                        .anyExchange().permitAll() // Authentication is handled by AuthenticationFilter
                );
        return http.build();
    }
}
