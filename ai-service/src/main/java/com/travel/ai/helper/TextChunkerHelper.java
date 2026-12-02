package com.travel.ai.helper;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.ai.constant.ChunkType;
import com.travel.ai.dto.ItineraryItemDto;
import com.travel.ai.dto.event.TourUpdatedEvent;
import com.travel.ai.entity.TourEmbeddingEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Helper thực hiện chiến lược Semantic Text Chunking cho RAG Du lịch:
 * 1. Metadata Chunk: Thông tin tổng quan Tour (Mã, điểm đến, giá, đối tượng phù hợp).
 * 2. Itinerary Day Chunks: Lịch trình chi tiết từng ngày của Tour.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TextChunkerHelper {

    private final ObjectMapper objectMapper;

    /**
     * Tách dữ liệu Tour thành các đoạn văn bản (Chunks) chuẩn ngữ nghĩa
     */
    public List<TourEmbeddingEntity> createChunks(TourUpdatedEvent tour) {
        List<TourEmbeddingEntity> chunks = new ArrayList<>();

        String tourLink = "/tours/" + tour.getTourId().toString();
        String hotelInfo = (tour.getHotelName() != null && !tour.getHotelName().isBlank())
                ? tour.getHotelName()
                : "Khách sạn & Resort Tiêu Chuẩn 4 Sao Trung Tâm";
        String pickupInfo = (tour.getPickupLocation() != null && !tour.getPickupLocation().isBlank())
                ? tour.getPickupLocation()
                : "Sân bay / Nhà ga trung tâm hoặc Điểm hẹn Văn phòng Lữ hành (07:30)";
        String dropoffInfo = (tour.getDropoffLocation() != null && !tour.getDropoffLocation().isBlank())
                ? tour.getDropoffLocation()
                : "Sân bay / Điểm đón ban đầu";
        String scheduleInfo = (tour.getScheduleSummary() != null && !tour.getScheduleSummary().isBlank())
                ? tour.getScheduleSummary()
                : "Khởi hành định kỳ hàng tuần";

        StringBuilder briefItin = new StringBuilder();
        if (tour.getItineraries() != null && !tour.getItineraries().isEmpty()) {
            for (ItineraryItemDto it : tour.getItineraries()) {
                briefItin.append(String.format("Ngày %d: %s. ",
                        it.getDayNumber() != null ? it.getDayNumber() : 1,
                        it.getTitle() != null ? it.getTitle() : ""));
            }
        }

        String departureInfo = (tour.getDepartureLocation() != null && !tour.getDepartureLocation().isBlank())
                ? tour.getDepartureLocation()
                : "Hà Nội / TP. Hồ Chí Minh";
        String transportInfo = (tour.getTransportation() != null && !tour.getTransportation().isBlank())
                ? tour.getTransportation()
                : "Xe du lịch đời mới";

        // 1. Tạo Metadata Chunk (Thông tin tổng quan kèm Nơi khởi hành, Phương tiện, Khách sạn, Điểm đón/trả, Giá vé và Lịch trình tóm tắt)
        String metadataContent = String.format(
                "Tour: %s (Mã Tour: %s). Nơi khởi hành: %s. Điểm đến / Tỉnh thành: %s. Phương tiện di chuyển: %s. Thời gian: %d ngày. Mức giá từ: %s VNĐ (Giá trẻ em: %s VNĐ). Khách sạn lưu trú: %s (%d sao). Điểm đón khách: %s. Điểm trả khách: %s. Lịch khởi hành: %s. Lịch trình tóm tắt: %sĐường dẫn xem chi tiết: %s. Đối tượng phù hợp: %s. Mô tả: %s",
                tour.getTitle(),
                tour.getCode() != null ? tour.getCode() : "N/A",
                departureInfo,
                tour.getDestination() != null ? tour.getDestination() : "N/A",
                transportInfo,
                tour.getDurationDays() != null ? tour.getDurationDays() : 1,
                tour.getMinPrice() != null ? tour.getMinPrice().toPlainString() : "Liên hệ",
                tour.getPriceChild() != null ? tour.getPriceChild().toPlainString() : "70% giá người lớn",
                hotelInfo,
                tour.getHotelStarRating() != null ? tour.getHotelStarRating() : 4,
                pickupInfo,
                dropoffInfo,
                scheduleInfo,
                briefItin.toString(),
                tourLink,
                tour.getSuitableFor() != null ? tour.getSuitableFor() : "Mọi đối tượng",
                tour.getDescription() != null ? tour.getDescription() : ""
        );

        Map<String, Object> metadataMap = new HashMap<>();
        metadataMap.put("tour_id", tour.getTourId().toString());
        metadataMap.put("tour_code", tour.getCode());
        metadataMap.put("title", tour.getTitle());
        metadataMap.put("departure_location", departureInfo);
        metadataMap.put("transportation", transportInfo);
        metadataMap.put("destination", tour.getDestination());
        metadataMap.put("price", tour.getMinPrice() != null ? tour.getMinPrice().doubleValue() : 0);
        metadataMap.put("price_child", tour.getPriceChild() != null ? tour.getPriceChild().doubleValue() : 0);
        metadataMap.put("hotel_name", hotelInfo);
        metadataMap.put("hotel_star_rating", tour.getHotelStarRating() != null ? tour.getHotelStarRating() : 4);
        metadataMap.put("pickup_location", pickupInfo);
        metadataMap.put("dropoff_location", dropoffInfo);
        metadataMap.put("schedule_summary", scheduleInfo);
        metadataMap.put("itinerary_summary", briefItin.toString().trim());
        metadataMap.put("tour_link", tourLink);
        metadataMap.put("chunk_type", ChunkType.METADATA.name());

        chunks.add(TourEmbeddingEntity.builder()
                .tourId(tour.getTourId())
                .chunkType(ChunkType.METADATA)
                .content(metadataContent)
                .metadata(toJsonString(metadataMap))
                .build());

        // 2. Tạo Itinerary Day Chunks (Chi tiết lịch trình từng ngày)
        if (tour.getItineraries() != null && !tour.getItineraries().isEmpty()) {
            for (ItineraryItemDto itinerary : tour.getItineraries()) {
                String dayContent = String.format(
                        "Tour %s - Ngày %d: %s. Lịch trình chi tiết: %s. Hoạt động: %s",
                        tour.getTitle(),
                        itinerary.getDayNumber() != null ? itinerary.getDayNumber() : 1,
                        itinerary.getTitle() != null ? itinerary.getTitle() : "",
                        itinerary.getDescription() != null ? itinerary.getDescription() : "",
                        itinerary.getActivity() != null ? itinerary.getActivity() : ""
                );

                Map<String, Object> dayMetadataMap = new HashMap<>();
                dayMetadataMap.put("tour_id", tour.getTourId().toString());
                dayMetadataMap.put("tour_code", tour.getCode());
                dayMetadataMap.put("title", tour.getTitle());
                dayMetadataMap.put("day_number", itinerary.getDayNumber());
                dayMetadataMap.put("chunk_type", ChunkType.ITINERARY_DAY.name());

                chunks.add(TourEmbeddingEntity.builder()
                        .tourId(tour.getTourId())
                        .chunkType(ChunkType.ITINERARY_DAY)
                        .content(dayContent)
                        .metadata(toJsonString(dayMetadataMap))
                        .build());
            }
        }

        return chunks;
    }

    private String toJsonString(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            log.error("Lỗi chuyển đổi metadata thành JSON string: {}", e.getMessage());
            return "{}";
        }
    }
}
