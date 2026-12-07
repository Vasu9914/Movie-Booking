package com.vasu.apigateway.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** Logs request and response bodies at the gateway to help trace API failures. */
@Component
public class HttpLoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(HttpLoggingFilter.class);
    private static final Pattern SENSITIVE_JSON_FIELD = Pattern.compile(
            "(?i)(\"(?:password|token|secret|authorization|razorpay_signature|razorpaysignature)\"\\s*:\\s*\")[^\"]*(\")");

    @Override
    public int getOrder() {
        // Run before authentication so rejected requests are logged too.
        return -3;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String requestId = UUID.randomUUID().toString();
        ServerHttpRequest request = exchange.getRequest();
        String method = request.getMethod() != null ? request.getMethod().name() : "UNKNOWN";
        String path = request.getURI().getPath();
        ServerHttpResponse response = exchange.getResponse();
        response.getHeaders().set("X-Request-Id", requestId);

        return DataBufferUtils.join(request.getBody())
                .defaultIfEmpty(exchange.getResponse().bufferFactory().wrap(new byte[0]))
                .flatMap(buffer -> {
                    byte[] requestBytes = readAndRelease(buffer);
                    log.info("[{}] --> {} {} body={}", requestId, method, path, formatBody(requestBytes));

                    ServerHttpRequest decoratedRequest = new ServerHttpRequestDecorator(request) {
                        @Override
                        public Flux<DataBuffer> getBody() {
                            return Flux.defer(() -> Flux.just(response.bufferFactory().wrap(requestBytes)));
                        }
                    };

                    ServerHttpResponse decoratedResponse = new ServerHttpResponseDecorator(response) {
                        @Override
                        public Mono<Void> writeWith(org.reactivestreams.Publisher<? extends DataBuffer> body) {
                            return DataBufferUtils.join(body)
                                    .map(HttpLoggingFilter::readAndRelease)
                                    .defaultIfEmpty(new byte[0])
                                    .flatMap(responseBytes -> {
                                        deduplicateCorsHeaders(this);
                                        log.info("[{}] <-- {} {} status={} body={}", requestId, method, path,
                                                getStatusCode(), "/internal/token".equals(path)
                                                        ? "<redacted service token>" : formatBody(responseBytes));
                                        return super.writeWith(Mono.just(bufferFactory().wrap(responseBytes)));
                                    });
                        }
                    };

                    return chain.filter(exchange.mutate()
                            .request(decoratedRequest)
                            .response(decoratedResponse)
                            .build());
                });
    }

    private static byte[] readAndRelease(DataBuffer buffer) {
        byte[] bytes = new byte[buffer.readableByteCount()];
        buffer.read(bytes);
        DataBufferUtils.release(buffer);
        return bytes;
    }

    private static void deduplicateCorsHeaders(ServerHttpResponse response) {
        for (String name : List.of("Access-Control-Allow-Origin", "Access-Control-Allow-Credentials")) {
            List<String> values = response.getHeaders().get(name);
            if (values == null || values.isEmpty()) {
                continue;
            }
            LinkedHashSet<String> uniqueValues = new LinkedHashSet<>();
            for (String value : values) {
                for (String part : value.split(",")) {
                    if (!part.isBlank()) {
                        uniqueValues.add(part.trim());
                    }
                }
            }
            response.getHeaders().set(name, String.join(", ", uniqueValues));
        }
    }

    private static String formatBody(byte[] bytes) {
        if (bytes.length == 0) {
            return "<empty>";
        }
        String body = new String(bytes, StandardCharsets.UTF_8);
        body = SENSITIVE_JSON_FIELD.matcher(body).replaceAll("$1[REDACTED]$2");
        int maxLength = 16_384;
        if (body.length() > maxLength) {
            return body.substring(0, maxLength) + "…<truncated>";
        }
        return body;
    }
}
