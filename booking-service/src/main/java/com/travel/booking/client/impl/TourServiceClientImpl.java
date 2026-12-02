package com.travel.booking.client.impl;

import com.travel.booking.client.TourServiceClient;
import com.travel.booking.client.dto.TourScheduleResponse;
import com.travel.common.core.dto.ApiResponse;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.UUID;

@Slf4j
@Component
public class TourServiceClientImpl implements TourServiceClient {

    private final RestClient restClient;

    public TourServiceClientImpl(
            RestClient.Builder restClientBuilder,
            @Value("${app.services.tour-service.url:http://localhost:8082}") String tourServiceUrl) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(2));
        requestFactory.setReadTimeout(Duration.ofSeconds(3));

        this.restClient = restClientBuilder
                .baseUrl(tourServiceUrl)
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public TourScheduleResponse getScheduleById(UUID scheduleId) {
        log.info("Gọi HTTP RestClient sang tour-service lấy giá và lịch khởi hành ID: {}", scheduleId);
        try {
            ApiResponse<TourScheduleResponse> response = restClient.get()
                    .uri("/api/v1/tours/schedules/{id}", scheduleId)
                    .retrieve()
                    .body(new ParameterizedTypeReference<ApiResponse<TourScheduleResponse>>() {
                    });

            if (response != null && response.data() != null) {
                return response.data();
            }

            throw BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                    "Không tìm thấy thông tin lịch khởi hành ID: " + scheduleId);
        } catch (BusinessException ex) {
            throw ex;
        } catch (HttpClientErrorException.NotFound ex) {
            log.warn("Không tìm thấy lịch khởi hành ID {} tại tour-service (HTTP 404)", scheduleId);
            throw BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                    "Không tìm thấy thông tin lịch khởi hành ID: " + scheduleId);
        } catch (HttpClientErrorException ex) {
            log.warn("tour-service trả lỗi client {} cho scheduleId {}: {}", ex.getStatusCode(), scheduleId, ex.getMessage());
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Yêu cầu tra cứu lịch khởi hành không hợp lệ");
        } catch (Exception e) {
            log.error("Không kết nối được tới tour-service cho scheduleId {}: {}", scheduleId, e.getMessage());
            throw BusinessException.of(ErrorCode.SERVICE_UNAVAILABLE,
                    "Dịch vụ lịch trình Tour hiện tạm thời gián đoạn, vui lòng thử lại sau ít phút");
        }
    }
}
