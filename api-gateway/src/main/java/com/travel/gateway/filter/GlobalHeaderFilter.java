package com.travel.gateway.filter;

import com.travel.common.core.security.InternalSignatureUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class GlobalHeaderFilter implements GlobalFilter, Ordered {

    private static final String X_USER_ID = "X-User-Id";
    private static final String X_USER_ROLES = "X-User-Roles";
    private static final String X_USER_EMAIL = "X-User-Email";

    @Value("${app.security.internal-secret:" + InternalSignatureUtils.DEFAULT_DEV_SECRET + "}")
    private String internalSecret;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // 1. Luôn xóa mọi header danh tính/chữ ký giả mạo do client gửi từ bên ngoài
        ServerHttpRequest sanitizedRequest = exchange.getRequest().mutate()
                .headers(headers -> {
                    headers.remove(X_USER_ID);
                    headers.remove(X_USER_ROLES);
                    headers.remove(X_USER_EMAIL);
                    headers.remove(InternalSignatureUtils.X_INTERNAL_TIMESTAMP);
                    headers.remove(InternalSignatureUtils.X_INTERNAL_SIGNATURE);
                })
                .build();

        ServerWebExchange sanitizedExchange = exchange.mutate().request(sanitizedRequest).build();

        // 2. Nếu có JWT đã xác thực thành công ở SecurityWebFilterChain -> trích xuất claim thật và ký HMAC nội bộ
        return ReactiveSecurityContextHolder.getContext()
                .map(SecurityContext::getAuthentication)
                .filter(JwtAuthenticationToken.class::isInstance)
                .cast(JwtAuthenticationToken.class)
                .map(jwtAuth -> {
                    Jwt jwt = jwtAuth.getToken();
                    String userId = jwt.getSubject() != null ? jwt.getSubject() : "";
                    String email = jwt.getClaimAsString("email") != null ? jwt.getClaimAsString("email") : "";
                    List<String> rolesList = jwt.getClaimAsStringList("roles");
                    String roles = (rolesList != null && !rolesList.isEmpty())
                            ? rolesList.stream().map(String::trim).collect(Collectors.joining(","))
                            : "ROLE_TOURIST";
                    String timestamp = String.valueOf(System.currentTimeMillis());
                    String signature = InternalSignatureUtils.sign(userId, roles, email, timestamp, internalSecret);

                    ServerHttpRequest signedRequest = sanitizedRequest.mutate()
                            .headers(headers -> {
                                headers.set(X_USER_ID, userId);
                                headers.set(X_USER_ROLES, roles);
                                if (!email.isBlank()) {
                                    headers.set(X_USER_EMAIL, email);
                                }
                                headers.set(InternalSignatureUtils.X_INTERNAL_TIMESTAMP, timestamp);
                                headers.set(InternalSignatureUtils.X_INTERNAL_SIGNATURE, signature);
                            })
                            .build();
                    return sanitizedExchange.mutate().request(signedRequest).build();
                })
                .defaultIfEmpty(sanitizedExchange)
                .flatMap(chain::filter);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
