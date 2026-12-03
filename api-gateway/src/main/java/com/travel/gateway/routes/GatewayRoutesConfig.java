package com.travel.gateway.routes;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;

import java.util.Set;

@Configuration
public class GatewayRoutesConfig {

    private static final Set<String> CIRCUIT_BREAKER_STATUS_CODES = Set.of(
            String.valueOf(HttpStatus.BAD_GATEWAY.value()),
            String.valueOf(HttpStatus.SERVICE_UNAVAILABLE.value()),
            String.valueOf(HttpStatus.GATEWAY_TIMEOUT.value())
    );

    @Value("${AUTH_SERVICE_URL:http://localhost:8081}")
    private String authServiceUrl;

    @Value("${TOUR_SERVICE_URL:http://localhost:8082}")
    private String tourServiceUrl;

    @Value("${BOOKING_SERVICE_URL:http://localhost:8083}")
    private String bookingServiceUrl;

    @Value("${PAYMENT_SERVICE_URL:http://localhost:8084}")
    private String paymentServiceUrl;

    @Value("${AI_SERVICE_URL:http://localhost:8085}")
    private String aiServiceUrl;

    @Bean
    public RouteLocator customRouteLocator(
            RouteLocatorBuilder builder,
            KeyResolver clientIpKeyResolver,
            @Qualifier("authRedisRateLimiter") RedisRateLimiter authRateLimiter,
            @Qualifier("aiRedisRateLimiter") RedisRateLimiter aiRateLimiter
    ) {
        return builder.routes()
                // Auth endpoints nhạy cảm: chống brute-force & spam OTP bằng Redis RequestRateLimiter
                .route("auth-sensitive-rate-limited", r -> r
                        .path("/api/v1/auth/login", "/api/v1/auth/forgot-password/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(authRateLimiter)
                                        .setKeyResolver(clientIpKeyResolver)
                                        .setStatusCode(HttpStatus.TOO_MANY_REQUESTS))
                                .circuitBreaker(c -> c
                                        .setName("authServiceCB")
                                        .setFallbackUri("forward:/fallback/auth")
                                        .setStatusCodes(CIRCUIT_BREAKER_STATUS_CODES)))
                        .uri(authServiceUrl))

                .route("auth-service", r -> r
                        .path("/api/v1/auth/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("authServiceCB")
                                .setFallbackUri("forward:/fallback/auth")
                                .setStatusCodes(CIRCUIT_BREAKER_STATUS_CODES)))
                        .uri(authServiceUrl))

                .route("tour-service", r -> r
                        .path("/api/v1/tours/**", "/api/v1/destinations/**", "/api/v1/schedules/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("tourServiceCB")
                                .setFallbackUri("forward:/fallback/tour")
                                .setStatusCodes(CIRCUIT_BREAKER_STATUS_CODES)))
                        .uri(tourServiceUrl))

                .route("booking-service", r -> r
                        .path("/api/v1/bookings/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("bookingServiceCB")
                                .setFallbackUri("forward:/fallback/booking")
                                .setStatusCodes(CIRCUIT_BREAKER_STATUS_CODES)))
                        .uri(bookingServiceUrl))

                .route("payment-service", r -> r
                        .path("/api/v1/payments/**")
                        .filters(f -> f.circuitBreaker(c -> c
                                .setName("paymentServiceCB")
                                .setFallbackUri("forward:/fallback/payment")
                                .setStatusCodes(CIRCUIT_BREAKER_STATUS_CODES)))
                        .uri(paymentServiceUrl))

                .route("ai-service", r -> r
                        .path("/api/v1/ai/**")
                        .filters(f -> f
                                .requestRateLimiter(c -> c
                                        .setRateLimiter(aiRateLimiter)
                                        .setKeyResolver(clientIpKeyResolver)
                                        .setStatusCode(HttpStatus.TOO_MANY_REQUESTS))
                                .circuitBreaker(c -> c
                                        .setName("aiServiceCB")
                                        .setFallbackUri("forward:/fallback/ai")
                                        .setStatusCodes(CIRCUIT_BREAKER_STATUS_CODES)))
                        .uri(aiServiceUrl))
                .build();
    }
}
