package com.travel.gateway.controller;

import com.travel.common.core.dto.ApiResponse;
import com.travel.common.core.exception.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/fallback")
public class FallbackController {

    @RequestMapping("/ai")
    public Mono<ResponseEntity<ApiResponse<Void>>> aiFallback(ServerWebExchange exchange) {
        return buildFallback(
                ErrorCode.AI_SERVICE_UNAVAILABLE.getCode(),
                "Trợ lý AI hiện đang tạm gián đoạn hoặc quá tải. Các tính năng đặt tour và thanh toán vẫn hoạt động bình thường.",
                exchange
        );
    }

    @RequestMapping("/auth")
    public Mono<ResponseEntity<ApiResponse<Void>>> authFallback(ServerWebExchange exchange) {
        return buildFallback(
                ErrorCode.INTERNAL_SERVER_ERROR.getCode(),
                "Dịch vụ xác thực đang tạm gián đoạn, vui lòng thử lại sau ít phút.",
                exchange
        );
    }

    @RequestMapping("/tour")
    public Mono<ResponseEntity<ApiResponse<Void>>> tourFallback(ServerWebExchange exchange) {
        return buildFallback(
                ErrorCode.INTERNAL_SERVER_ERROR.getCode(),
                "Dịch vụ danh mục tour đang tạm gián đoạn, vui lòng thử lại sau ít phút.",
                exchange
        );
    }

    @RequestMapping("/booking")
    public Mono<ResponseEntity<ApiResponse<Void>>> bookingFallback(ServerWebExchange exchange) {
        return buildFallback(
                ErrorCode.INTERNAL_SERVER_ERROR.getCode(),
                "Dịch vụ đặt tour đang tạm gián đoạn, vui lòng thử lại sau ít phút.",
                exchange
        );
    }

    @RequestMapping("/payment")
    public Mono<ResponseEntity<ApiResponse<Void>>> paymentFallback(ServerWebExchange exchange) {
        return buildFallback(
                ErrorCode.INTERNAL_SERVER_ERROR.getCode(),
                "Dịch vụ thanh toán đang tạm gián đoạn, vui lòng thử lại sau ít phút.",
                exchange
        );
    }

    private Mono<ResponseEntity<ApiResponse<Void>>> buildFallback(String code, String message, ServerWebExchange exchange) {
        String path = exchange.getRequest().getPath().value();
        ApiResponse<Void> body = ApiResponse.error(code, message, path);
        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body));
    }
}
