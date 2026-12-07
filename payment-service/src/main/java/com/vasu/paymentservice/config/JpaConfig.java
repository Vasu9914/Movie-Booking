package com.vasu.paymentservice.config;

import com.vasu.paymentservice.security.GatewayServiceTokenProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.web.client.RestTemplate;

@Configuration
@EnableJpaAuditing
public class JpaConfig {

    @Bean
    public RestTemplate restTemplate(GatewayServiceTokenProvider tokenProvider) {
        RestTemplate restTemplate = new RestTemplate();
        restTemplate.getInterceptors().add((request, body, execution) -> {
            request.getHeaders().setBearerAuth(tokenProvider.getToken());
            return execution.execute(request, body);
        });
        return restTemplate;
    }
}
