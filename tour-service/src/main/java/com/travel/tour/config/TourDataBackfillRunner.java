package com.travel.tour.config;

import com.travel.tour.entity.TourEntity;
import com.travel.tour.mapper.TourMapper;
import com.travel.tour.repository.TourRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Chuẩn hóa dữ liệu hậu cần cho các Tour cũ đang để trống (NULL) trong CSDL.
 * Hoạt động hoàn toàn Idempotent: tuyệt đối không ghi đè dữ liệu Admin đã cấu hình.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TourDataBackfillRunner implements CommandLineRunner {

    private final TourRepository tourRepository;

    @Override
    @Transactional
    public void run(String... args) {
        List<TourEntity> allTours = tourRepository.findAll();
        if (allTours.isEmpty()) {
            return;
        }

        int updatedCount = 0;
        for (TourEntity tour : allTours) {
            // Đảm bảo nạp destinations để suy luận ngữ cảnh chính xác
            if (tour.getDestinations() != null) {
                tour.getDestinations().size();
            }

            boolean modified = false;

            if (isBlank(tour.getDepartureLocation())) {
                tour.setDepartureLocation(TourMapper.resolveDepartureLocationStatic(tour));
                modified = true;
            }
            if (isBlank(tour.getTransportation())) {
                tour.setTransportation(TourMapper.resolveTransportationStatic(tour));
                modified = true;
            }
            if (isBlank(tour.getHotelName())) {
                tour.setHotelName(TourMapper.resolveHotelNameStatic(tour));
                modified = true;
            }
            if (tour.getHotelStarRating() == null || tour.getHotelStarRating() <= 0) {
                tour.setHotelStarRating(TourMapper.resolveHotelStarRatingStatic(tour));
                modified = true;
            }
            if (isBlank(tour.getPickupLocation())) {
                tour.setPickupLocation(TourMapper.resolvePickupLocationStatic(tour));
                modified = true;
            }
            if (isBlank(tour.getDropoffLocation())) {
                tour.setDropoffLocation(TourMapper.resolveDropoffLocationStatic(tour));
                modified = true;
            }
            if (isBlank(tour.getIncludedServices())) {
                tour.setIncludedServices(TourMapper.joinLines(TourMapper.resolveIncludedServicesStatic(tour)));
                modified = true;
            }
            if (isBlank(tour.getExcludedServices())) {
                tour.setExcludedServices(TourMapper.joinLines(TourMapper.resolveExcludedServicesStatic(tour)));
                modified = true;
            }

            if (modified) {
                tourRepository.save(tour);
                updatedCount++;
            }
        }

        if (updatedCount > 0) {
            log.info("Đã chuẩn hóa dữ liệu Nơi khởi hành, Phương tiện & Chính sách cho {} tour trong CSDL.", updatedCount);
        }
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}

