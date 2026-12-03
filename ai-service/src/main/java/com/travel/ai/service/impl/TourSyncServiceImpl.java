package com.travel.ai.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.ai.dto.ItineraryItemDto;
import com.travel.ai.dto.event.TourUpdatedEvent;
import com.travel.ai.service.CompanyPolicyService;
import com.travel.ai.service.SemanticCacheService;
import com.travel.ai.service.TourIngestionService;
import com.travel.ai.service.TourSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class TourSyncServiceImpl implements TourSyncService {

    private static final int PAGE_SIZE = 50;
    private static final int MAX_PAGES = 100;

    private final TourIngestionService tourIngestionService;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final SemanticCacheService semanticCacheService;
    private final CompanyPolicyService companyPolicyService;

    @Value("${app.services.tour-service-url:http://localhost:8082}")
    private String tourServiceUrl;

    @Override
    public int syncAllToursFromTourService() {
        log.info("Bắt đầu quy trình đồng bộ toàn bộ Tour thật từ Tour Service (URL: {})...", tourServiceUrl);

        // 1. Gọi HTTP lấy HẾT tất cả các trang và chi tiết tour trước — tuyệt đối KHÔNG xóa DB trước khi tải xong!
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(15000);
        RestClient restClient = RestClient.builder()
                .baseUrl(tourServiceUrl)
                .requestFactory(factory)
                .build();

        List<String> allTourIds = new ArrayList<>();
        int page = 0;
        while (page < MAX_PAGES) {
            JsonNode listResponse;
            try {
                String jsonStr = restClient.get()
                        .uri("/api/v1/tours?page=" + page + "&size=" + PAGE_SIZE)
                        .retrieve()
                        .body(String.class);
                listResponse = objectMapper.readTree(jsonStr);
            } catch (Exception e) {
                log.error("Không thể kết nối đến Tour Service tại '{}' (page={}): {}", tourServiceUrl, page, e.getMessage());
                throw new RuntimeException("Không thể kết nối đến Tour Service để đồng bộ: " + e.getMessage(), e);
            }

            if (listResponse == null || !listResponse.has("data")) {
                break;
            }
            JsonNode dataNode = listResponse.path("data");
            JsonNode contentArray = dataNode.path("content");
            if (!contentArray.isArray() || contentArray.isEmpty()) {
                break;
            }

            for (JsonNode item : contentArray) {
                String tourIdStr = item.path("tourId").asText("");
                if (!tourIdStr.isBlank()) {
                    allTourIds.add(tourIdStr);
                }
            }

            boolean isLast = dataNode.path("last").asBoolean(false);
            int totalPages = dataNode.path("totalPages").asInt(1);
            page++;
            if (isLast || page >= totalPages) {
                break;
            }
        }

        // Tải chi tiết từng tour vào bộ nhớ trước khi chạm vào bảng tour_embeddings
        List<TourUpdatedEvent> fetchedEvents = new ArrayList<>(allTourIds.size());
        for (String tourIdStr : allTourIds) {
            try {
                String detailJsonStr = restClient.get()
                        .uri("/api/v1/tours/" + tourIdStr)
                        .retrieve()
                        .body(String.class);

                JsonNode detailResponse = objectMapper.readTree(detailJsonStr);
                if (detailResponse == null || !detailResponse.has("data")) {
                    continue;
                }
                TourUpdatedEvent event = convertDetailJsonToEvent(detailResponse.path("data"));
                if ("PUBLISHED".equalsIgnoreCase(event.getStatus())) {
                    fetchedEvents.add(event);
                }
            } catch (Exception ex) {
                log.error("Lỗi khi tải chi tiết Tour ID {}: {}", tourIdStr, ex.getMessage());
            }
        }

        // 2. Chỉ sau khi tải dữ liệu thành công mới đảm bảo chính sách, thay thế embedding cũ và xóa cache bằng SCAN
        try {
            companyPolicyService.initCompanyPolicies();
        } catch (Exception e) {
            log.warn("Cảnh báo khi nạp chính sách trong sync: {}", e.getMessage());
        }

        jdbcTemplate.update("DELETE FROM tour_embeddings WHERE chunk_type != 'POLICY'");
        log.info("Đã thay thế dữ liệu tour_embeddings cũ để nạp {} tour thật.", fetchedEvents.size());

        int syncedCount = 0;
        for (TourUpdatedEvent event : fetchedEvents) {
            try {
                tourIngestionService.processTourUpdate(event);
                syncedCount++;
            } catch (Exception ex) {
                log.error("Lỗi khi nạp Vector DB cho Tour ID {}: {}", event.getTourId(), ex.getMessage());
            }
        }

        semanticCacheService.evictAll();
        log.info("HOÀN TẤT ĐỒNG BỘ: Đã nạp thành công {} tour thật vào Vector DB!", syncedCount);
        return syncedCount;
    }

    private TourUpdatedEvent convertDetailJsonToEvent(JsonNode data) {
        UUID tourId = UUID.fromString(data.path("tourId").asText());
        String code = data.path("code").asText("N/A");
        String title = data.path("title").asText("Tour Du Lịch");
        String description = data.path("description").asText("");
        String status = data.path("status").asText("PUBLISHED");

        // Trích xuất điểm đến từ dữ liệu thật của tour-service
        List<String> destList = new ArrayList<>();
        JsonNode destinationsNode = data.path("destinations");
        if (destinationsNode.isArray()) {
            for (JsonNode d : destinationsNode) {
                String name = d.path("name").asText("").trim();
                String city = d.path("city").asText("").trim();
                if (!city.isBlank() && !name.contains(city) && !name.isBlank()) {
                    destList.add(name + " (" + city + ")");
                } else if (!name.isBlank()) {
                    destList.add(name);
                } else if (!city.isBlank()) {
                    destList.add(city);
                }
            }
        }
        String destinationStr = destList.isEmpty() ? null : String.join(", ", destList);

        // Trích xuất mức giá nhỏ nhất từ lịch khởi hành tương lai (không bịa đặt giá 4.500.000đ)
        BigDecimal minPrice = null;
        BigDecimal minChildPrice = null;
        List<String> scheduleSummaries = new ArrayList<>();
        OffsetDateTime now = OffsetDateTime.now();

        JsonNode schedulesNode = data.path("schedules");
        if (schedulesNode.isArray()) {
            for (JsonNode s : schedulesNode) {
                String dep = s.path("departureTime").asText("");
                boolean isFuture = true;
                if (!dep.isBlank()) {
                    try {
                        isFuture = OffsetDateTime.parse(dep).isAfter(now);
                    } catch (Exception ignored) {}
                }
                if (!isFuture) {
                    continue;
                }

                if (s.has("priceAdult") && !s.path("priceAdult").isNull()) {
                    BigDecimal price = new BigDecimal(s.path("priceAdult").asText());
                    if (minPrice == null || price.compareTo(minPrice) < 0) {
                        minPrice = price;
                    }
                }
                if (s.has("priceChild") && !s.path("priceChild").isNull()) {
                    BigDecimal childP = new BigDecimal(s.path("priceChild").asText());
                    if (minChildPrice == null || childP.compareTo(minChildPrice) < 0) {
                        minChildPrice = childP;
                    }
                }
                int avail = s.path("availableSeats").asInt(0);
                if (!dep.isBlank()) {
                    String shortDate = dep.length() >= 10 ? dep.substring(0, 10) : dep;
                    scheduleSummaries.add(shortDate + " (còn " + avail + " chỗ)");
                }
            }
        }
        if (minPrice != null && minChildPrice == null) {
            minChildPrice = minPrice.multiply(new BigDecimal("0.75")).setScale(2, RoundingMode.HALF_UP);
        }

        String hotelName = data.path("hotelName").isNull() ? null : trimToNull(data.path("hotelName").asText(""));
        Integer hotelStars = (data.has("hotelStarRating") && !data.path("hotelStarRating").isNull()
                && data.path("hotelStarRating").asInt(0) > 0)
                ? data.path("hotelStarRating").asInt()
                : null;
        String pickupLocation = data.path("pickupLocation").isNull() ? null : trimToNull(data.path("pickupLocation").asText(""));
        String dropoffLocation = data.path("dropoffLocation").isNull() ? null : trimToNull(data.path("dropoffLocation").asText(""));
        String departureLocation = data.path("departureLocation").isNull() ? null : trimToNull(data.path("departureLocation").asText(""));
        String transportation = data.path("transportation").isNull() ? null : trimToNull(data.path("transportation").asText(""));

        List<ItineraryItemDto> itineraries = new ArrayList<>();
        JsonNode itinNode = data.path("itineraries");
        if (itinNode.isArray()) {
            for (JsonNode it : itinNode) {
                itineraries.add(ItineraryItemDto.builder()
                        .dayNumber(it.path("dayNumber").asInt(1))
                        .title(it.path("title").asText(""))
                        .description(it.path("content").asText(""))
                        .activity("Tham quan, trải nghiệm")
                        .build());
            }
        }

        return TourUpdatedEvent.builder()
                .tourId(tourId)
                .code(code)
                .title(title)
                .description(description)
                .status(status)
                .destination(destinationStr)
                .departureLocation(departureLocation)
                .transportation(transportation)
                .minPrice(minPrice)
                .priceChild(minChildPrice)
                .durationDays(itineraries.isEmpty() ? null : itineraries.size())
                .hotelName(hotelName)
                .hotelStarRating(hotelStars)
                .pickupLocation(pickupLocation)
                .dropoffLocation(dropoffLocation)
                .scheduleSummary(scheduleSummaries.isEmpty() ? null : String.join("; ", scheduleSummaries))
                .itineraries(itineraries)
                .build();
    }

    private String trimToNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return raw.trim();
    }
}
