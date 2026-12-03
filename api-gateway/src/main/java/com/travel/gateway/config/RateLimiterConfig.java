package com.travel.gateway.config;

import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;

@Configuration
public class RateLimiterConfig {

    @Bean
    @Primary
    public KeyResolver clientIpKeyResolver() {
        return exchange -> {
            String forwarded = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                String firstIp = forwarded.split(",")[0].trim();
                if (!firstIp.isBlank()) {
                    return Mono.just(firstIp);
                }
            }
            InetSocketAddress remote = exchange.getRequest().getRemoteAddress();
            if (remote != null && remote.getAddress() != null) {
                return Mono.just(remote.getAddress().getHostAddress());
            }
            return Mono.just("unknown-client");
        };
    }

    /**
     * Chống brute-force đăng nhập & spam OTP: 5 yêu cầu liên tiếp, hồi 1 yêu cầu mỗi giây.
     */
    @Bean("authRedisRateLimiter")
    @Primary
    public RedisRateLimiter authRedisRateLimiter() {
        return new RedisRateLimiter(1, 5, 1);
    }

    /**
     * Giới hạn tần suất gọi trợ lý AI để bảo vệ quota Gemini API: 10 req/s, burst 20.
     */
    @Bean("aiRedisRateLimiter")
    public RedisRateLimiter aiRedisRateLimiter() {
        return new RedisRateLimiter(10, 20, 1);
    }
}
