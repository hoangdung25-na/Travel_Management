package com.travel.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

@Configuration
public class RateLimiterConfig {

    @Value("${app.rate-limit.trust-proxy:false}")
    private boolean trustProxy;

    public RateLimiterConfig() {
    }

    public RateLimiterConfig(boolean trustProxy) {
        this.trustProxy = trustProxy;
    }

    @Bean("clientIpKeyResolver")
    @Primary
    public KeyResolver clientIpKeyResolver() {
        return exchange -> Mono.just(resolveClientIp(exchange));
    }

    /**
     * Ưu tiên định danh theo JWT subject (userId) khi đã đăng nhập; fallback về IP
     * thật nếu chưa đăng nhập.
     */
    @Bean("userOrIpKeyResolver")
    public KeyResolver userOrIpKeyResolver() {
        return exchange -> ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(auth -> auth.getToken().getSubject())
                .filter(sub -> sub != null && !sub.isBlank())
                .map(sub -> "user:" + sub)
                .switchIfEmpty(Mono.fromSupplier(() -> "ip:" + resolveClientIp(exchange)));
    }

    String resolveClientIp(ServerWebExchange exchange) {
        if (trustProxy) {
            // Khi đứng sau 1 reverse proxy tin cậy (Nginx/Cloudflare), hop cuối cùng do
            // proxy gắn mới là IP thật của client
            String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String[] parts = forwarded.split(",");
                for (int i = parts.length - 1; i >= 0; i--) {
                    String candidate = parts[i].trim();
                    if (!candidate.isBlank()) {
                        return candidate;
                    }
                }
            }
        }
        InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
        if (remote != null && remote.getAddress() != null) {
            return remote.getAddress().getHostAddress();
        }
        return "unknown-client";
    }

    /**
     * Chống brute-force đăng nhập, đăng ký & spam OTP: 5 yêu cầu liên tiếp, hồi 1
     * yêu cầu/giây.
     */
    @Bean("authRedisRateLimiter")
    @Primary
    public RedisRateLimiter authRedisRateLimiter() {
        return new RedisRateLimiter(1, 5, 1);
    }

    /**
     * Giới hạn chặt cho khách vãng lai gọi AI: 2 req/s, burst 5 theo IP thật.
     */
    @Bean("aiAnonymousRedisRateLimiter")
    public RedisRateLimiter aiAnonymousRedisRateLimiter() {
        return new RedisRateLimiter(2, 5, 1);
    }

    /**
     * Giới hạn cho người dùng đã đăng nhập gọi AI: 5 req/s, burst 10 theo userId.
     */
    @Bean("aiAuthenticatedRedisRateLimiter")
    public RedisRateLimiter aiAuthenticatedRedisRateLimiter() {
        return new RedisRateLimiter(5, 10, 1);
    }

    /**
     * Giới hạn tần suất cho đặt tour & khởi tạo thanh toán: 5 req/s, burst 15.
     */
    @Bean("bookingPaymentRedisRateLimiter")
    public RedisRateLimiter bookingPaymentRedisRateLimiter() {
        return new RedisRateLimiter(5, 15, 1);
    }
}
