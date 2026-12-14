package com.travel.gateway.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RateLimiterConfigTest {

    @Test
    void clientIpKeyResolver_whenTrustProxyFalse_ignoresSpoofedXForwardedFor() {
        RateLimiterConfig config = new RateLimiterConfig(false);
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/ai/chat")
                .header("X-Forwarded-For", "1.2.3.4, 5.6.7.8")
                .remoteAddress(new InetSocketAddress("192.168.1.50", 12345))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        String resolved = config.clientIpKeyResolver().resolve(exchange).block();
        assertThat(resolved).isEqualTo("192.168.1.50");
    }

    @Test
    void clientIpKeyResolver_whenTrustProxyTrue_usesRightmostForwardedHop() {
        RateLimiterConfig config = new RateLimiterConfig(true);
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/ai/chat")
                .header("X-Forwarded-For", "9.9.9.9, 203.0.113.42")
                .remoteAddress(new InetSocketAddress("10.0.0.1", 12345))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        String resolved = config.clientIpKeyResolver().resolve(exchange).block();
        assertThat(resolved).isEqualTo("203.0.113.42");
    }

    @Test
    void userOrIpKeyResolver_whenAuthenticated_usesJwtSubject() {
        RateLimiterConfig config = new RateLimiterConfig(false);
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/ai/chat")
                .remoteAddress(new InetSocketAddress("192.168.1.50", 12345))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        Jwt jwt = new Jwt("token-val", Instant.now(), Instant.now().plusSeconds(900),
                Map.of("alg", "RS256"), Map.of("sub", "user-123"));
        JwtAuthenticationToken auth = new JwtAuthenticationToken(jwt);

        String resolved = config.userOrIpKeyResolver().resolve(exchange)
                .contextWrite(ReactiveSecurityContextHolder.withAuthentication(auth))
                .block();
        assertThat(resolved).isEqualTo("user:user-123");
    }

    @Test
    void userOrIpKeyResolver_whenAnonymous_fallsBackToRealIp() {
        RateLimiterConfig config = new RateLimiterConfig(false);
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/ai/chat")
                .header("X-Forwarded-For", "8.8.8.8")
                .remoteAddress(new InetSocketAddress("192.168.1.77", 12345))
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        String resolved = config.userOrIpKeyResolver().resolve(exchange).block();
        assertThat(resolved).isEqualTo("ip:192.168.1.77");
    }
}
