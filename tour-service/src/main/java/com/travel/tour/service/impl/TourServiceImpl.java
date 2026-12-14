package com.travel.tour.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.security.context.UserContext;
import com.travel.tour.constant.OutboxStatus;
import com.travel.tour.constant.TourStatus;
import com.travel.tour.dto.CreateScheduleRequest;
import com.travel.tour.dto.CreateTourRequest;
import com.travel.tour.dto.TourSearchCriteria;
import com.travel.tour.dto.UpdateScheduleRequest;
import com.travel.tour.dto.UpdateTourRequest;
import com.travel.tour.entity.DestinationEntity;
import com.travel.tour.entity.ItineraryEntity;
import com.travel.tour.entity.OutboxEventEntity;
import com.travel.tour.entity.TourEntity;
import com.travel.tour.entity.TourImageEntity;
import com.travel.tour.entity.TourScheduleEntity;
import com.travel.tour.mapper.TourMapper;
import com.travel.tour.mapper.TourScheduleMapper;
import com.travel.tour.repository.DestinationRepository;
import com.travel.tour.repository.OutboxEventRepository;
import com.travel.tour.repository.TourRepository;
import com.travel.tour.repository.TourScheduleRepository;
import com.travel.tour.repository.specification.TourSpecification;
import com.travel.tour.service.TourService;
import com.travel.tour.viewmodel.TourDetailVm;
import com.travel.tour.viewmodel.TourScheduleVm;
import com.travel.tour.viewmodel.TourVm;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.travel.tour.config.TourCacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class TourServiceImpl implements TourService {

    private static final Pattern DURATION_DAYS_PATTERN = Pattern.compile("(\\d+)");

    private final TourRepository tourRepository;
    private final TourScheduleRepository tourScheduleRepository;
    private final DestinationRepository destinationRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final TourMapper tourMapper;
    private final TourScheduleMapper tourScheduleMapper;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public TourDetailVm createTour(CreateTourRequest request) {
        log.info("Tạo mới Tour với mã: {}", request.code());

        if (tourRepository.existsByCode(request.code())) {
            throw BusinessException.of(ErrorCode.TOUR_CODE_EXISTS,
                    "Mã Tour đã tồn tại trong hệ thống: " + request.code());
        }

        TourEntity tour = tourMapper.toEntity(request);
        tour.setStatus(request.status() != null ? request.status() : TourStatus.PUBLISHED);

        if (request.imageUrl() != null) tour.setImageUrl(request.imageUrl());
        if (request.duration() != null) tour.setDuration(request.duration());
        if (request.departureLocation() != null) tour.setDepartureLocation(trimOrNull(request.departureLocation()));
        if (request.transportation() != null) tour.setTransportation(trimOrNull(request.transportation()));
        if (request.hotelName() != null) tour.setHotelName(trimOrNull(request.hotelName()));
        if (request.hotelStarRating() != null) tour.setHotelStarRating(request.hotelStarRating());
        if (request.pickupLocation() != null) tour.setPickupLocation(trimOrNull(request.pickupLocation()));
        if (request.dropoffLocation() != null) tour.setDropoffLocation(trimOrNull(request.dropoffLocation()));
        if (request.mapLocation() != null) tour.setMapLocation(trimOrNull(request.mapLocation()));
        if (request.includedServices() != null) {
            tour.setIncludedServices(TourMapper.joinLines(request.includedServices()));
        }
        if (request.excludedServices() != null) {
            tour.setExcludedServices(TourMapper.joinLines(request.excludedServices()));
        }

        // Gắn quan hệ 2 chiều giữa Tour và Itineraries
        if (tour.getItineraries() != null) {
            tour.getItineraries().forEach(itinerary -> itinerary.setTour(tour));
        }

        // Đính kèm danh sách ảnh (Gallery) nếu có
        if (request.images() != null && !request.images().isEmpty()) {
            List<TourImageEntity> images = new ArrayList<>();
            for (int i = 0; i < request.images().size(); i++) {
                var imgReq = request.images().get(i);
                if (imgReq.imageUrl() != null && !imgReq.imageUrl().isBlank()) {
                    images.add(TourImageEntity.builder()
                            .tour(tour)
                            .imageUrl(imgReq.imageUrl().trim())
                            .caption(imgReq.caption())
                            .isPrimary(Boolean.TRUE.equals(imgReq.isPrimary()))
                            .displayOrder(imgReq.displayOrder() != null ? imgReq.displayOrder() : i)
                            .build());
                }
            }
            tour.setImages(images);
        }

        // Đính kèm danh sách địa điểm nếu có
        if (request.destinationIds() != null && !request.destinationIds().isEmpty()) {
            List<DestinationEntity> destinations = destinationRepository.findByIdIn(request.destinationIds());
            tour.setDestinations(new HashSet<>(destinations));
        }

        TourEntity savedTour = tourRepository.save(tour);
        TourDetailVm detailVm = tourMapper.toTourDetailVm(savedTour);

        // Ghi bản tin Outbox Event để báo cho ai-service cập nhật Vector Embeddings
        saveOutboxEvent("TourUpdatedEvent", savedTour.getId().toString(), buildTourUpdatedPayload(savedTour, detailVm));

        log.info("Tạo Tour thành công với ID: {}", savedTour.getId());
        return detailVm;
    }

    @Override
    @Transactional(readOnly = true)
    public TourDetailVm getTourById(UUID id) {
        log.info("Tra cứu chi tiết Tour ID: {}", id);
        TourEntity tour = tourRepository.findById(id)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_NOT_FOUND, "Không tìm thấy Tour với ID: " + id));

        if (tour.getStatus() != TourStatus.PUBLISHED && !isCurrentUserAdmin()) {
            throw BusinessException.of(ErrorCode.TOUR_NOT_FOUND, "Không tìm thấy Tour với ID: " + id);
        }

        initializeCollections(tour);
        return tourMapper.toTourDetailVm(tour);
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(
            cacheNames = TourCacheConfig.CACHE_TOUR_DETAIL,
            key = "(#root.target.isCurrentUserAdmin() ? 'admin:' : 'pub:') + #idOrCode",
            unless = "#result == null"
    )
    public TourDetailVm getTourById(String idOrCode) {
        log.info("Tra cứu chi tiết Tour ID/Code: {}", idOrCode);
        TourEntity tour = null;

        try {
            UUID uuid = UUID.fromString(idOrCode);
            tour = tourRepository.findById(uuid).orElse(null);
        } catch (IllegalArgumentException ignored) {
        }

        if (tour == null) {
            tour = tourRepository.findByCode(idOrCode)
                    .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_NOT_FOUND,
                            "Không tìm thấy Tour với mã/ID: " + idOrCode));
        }

        if (tour.getStatus() != TourStatus.PUBLISHED && !isCurrentUserAdmin()) {
            throw BusinessException.of(ErrorCode.TOUR_NOT_FOUND,
                    "Không tìm thấy Tour với mã/ID: " + idOrCode);
        }

        initializeCollections(tour);
        return tourMapper.toTourDetailVm(tour);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = TourCacheConfig.CACHE_TOUR_DETAIL, allEntries = true)
    public TourDetailVm updateTour(UUID id, UpdateTourRequest request) {
        log.info("Cập nhật thông tin Tour ID: {}", id);
        TourEntity tour = tourRepository.findById(id)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_NOT_FOUND, "Không tìm thấy Tour với ID: " + id));

        tour.setTitle(request.title());
        tour.setDescription(request.description());
        if (request.status() != null) tour.setStatus(request.status());
        if (request.imageUrl() != null) tour.setImageUrl(request.imageUrl());
        if (request.duration() != null) tour.setDuration(request.duration());
        if (request.departureLocation() != null) tour.setDepartureLocation(trimOrNull(request.departureLocation()));
        if (request.transportation() != null) tour.setTransportation(trimOrNull(request.transportation()));
        if (request.hotelName() != null) tour.setHotelName(trimOrNull(request.hotelName()));
        if (request.hotelStarRating() != null) tour.setHotelStarRating(request.hotelStarRating());
        if (request.pickupLocation() != null) tour.setPickupLocation(trimOrNull(request.pickupLocation()));
        if (request.dropoffLocation() != null) tour.setDropoffLocation(trimOrNull(request.dropoffLocation()));
        if (request.mapLocation() != null) tour.setMapLocation(trimOrNull(request.mapLocation()));
        if (request.includedServices() != null) {
            tour.setIncludedServices(TourMapper.joinLines(request.includedServices()));
        }
        if (request.excludedServices() != null) {
            tour.setExcludedServices(TourMapper.joinLines(request.excludedServices()));
        }

        if (request.destinationIds() != null) {
            List<DestinationEntity> destinations = destinationRepository.findByIdIn(request.destinationIds());
            tour.setDestinations(new HashSet<>(destinations));
        }

        if (request.images() != null) {
            if (tour.getImages() == null) {
                tour.setImages(new ArrayList<>());
            } else {
                tour.getImages().clear();
            }
            for (int i = 0; i < request.images().size(); i++) {
                var imgReq = request.images().get(i);
                if (imgReq.imageUrl() != null && !imgReq.imageUrl().isBlank()) {
                    tour.getImages().add(TourImageEntity.builder()
                            .tour(tour)
                            .imageUrl(imgReq.imageUrl().trim())
                            .caption(imgReq.caption())
                            .isPrimary(Boolean.TRUE.equals(imgReq.isPrimary()))
                            .displayOrder(imgReq.displayOrder() != null ? imgReq.displayOrder() : i)
                            .build());
                }
            }
        }

        if (request.itineraries() != null) {
            if (tour.getItineraries() == null) {
                tour.setItineraries(new ArrayList<>());
            } else {
                tour.getItineraries().clear();
            }
            for (int i = 0; i < request.itineraries().size(); i++) {
                var itReq = request.itineraries().get(i);
                if (itReq.title() != null && !itReq.title().isBlank()) {
                    tour.getItineraries().add(ItineraryEntity.builder()
                            .tour(tour)
                            .dayNumber(itReq.dayNumber() != null ? itReq.dayNumber() : (i + 1))
                            .title(itReq.title().trim())
                            .content(itReq.content() != null ? itReq.content().trim() : "")
                            .build());
                }
            }
        }

        TourEntity updatedTour = tourRepository.save(tour);
        initializeCollections(updatedTour);

        TourDetailVm detailVm = tourMapper.toTourDetailVm(updatedTour);
        saveOutboxEvent("TourUpdatedEvent", updatedTour.getId().toString(), buildTourUpdatedPayload(updatedTour, detailVm));

        return detailVm;
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = TourCacheConfig.CACHE_TOUR_DETAIL, allEntries = true)
    public void deleteTour(UUID id) {
        log.info("Xóa Tour ID: {}", id);
        TourEntity tour = tourRepository.findById(id)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_NOT_FOUND, "Không tìm thấy Tour với ID: " + id));

        List<TourScheduleEntity> schedules = tourScheduleRepository.findByTourId(id);
        boolean hasBookedSchedule = schedules.stream()
                .anyMatch(s -> s.getAvailableSeats() != null && s.getTotalSeats() != null
                        && s.getAvailableSeats() < s.getTotalSeats());
        if (hasBookedSchedule) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Không thể xóa Tour vì đã có lịch khởi hành có khách đặt chỗ");
        }

        tourRepository.delete(tour);
        saveOutboxEvent("TourDeletedEvent", id.toString(), Map.of("tourId", id.toString()));
        log.info("Đã xóa Tour thành công với ID: {}", id);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = TourCacheConfig.CACHE_TOUR_DETAIL, allEntries = true)
    public TourScheduleVm addSchedule(UUID tourId, CreateScheduleRequest request) {
        log.info("Thêm lịch khởi hành cho Tour ID: {}", tourId);
        validateScheduleTimes(request.departureTime(), request.arrivalTime());

        TourEntity tour = tourRepository.findById(tourId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_NOT_FOUND, "Không tìm thấy Tour với ID: " + tourId));

        TourScheduleEntity schedule = tourScheduleMapper.toEntity(request);
        schedule.setTour(tour);

        TourScheduleEntity savedSchedule = tourScheduleRepository.save(schedule);
        initializeCollections(tour);
        if (tour.getSchedules() == null) {
            tour.setSchedules(new ArrayList<>());
        }
        boolean alreadyPresent = tour.getSchedules().stream()
                .anyMatch(s -> savedSchedule.getId() != null && savedSchedule.getId().equals(s.getId()));
        if (!alreadyPresent) {
            tour.getSchedules().add(savedSchedule);
        }

        TourDetailVm detailVm = tourMapper.toTourDetailVm(tour);
        saveOutboxEvent("TourUpdatedEvent", tour.getId().toString(), buildTourUpdatedPayload(tour, detailVm));

        return tourScheduleMapper.toVm(savedSchedule);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = TourCacheConfig.CACHE_TOUR_DETAIL, allEntries = true)
    public TourScheduleVm updateSchedule(UUID tourId, UUID scheduleId, UpdateScheduleRequest request) {
        log.info("Cập nhật lịch khởi hành ID: {} của Tour ID: {}", scheduleId, tourId);
        validateScheduleTimes(request.departureTime(), request.arrivalTime());

        TourScheduleEntity schedule = tourScheduleRepository.findByIdWithLock(scheduleId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                        "Không tìm thấy lịch khởi hành ID: " + scheduleId));

        if (schedule.getTour() == null || !schedule.getTour().getId().equals(tourId)) {
            throw BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                    "Lịch khởi hành không thuộc Tour này");
        }

        int bookedSeats = Math.max(0, schedule.getTotalSeats() - schedule.getAvailableSeats());
        if (request.totalSeats() < bookedSeats) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Tổng số chỗ mới (" + request.totalSeats() + ") không được nhỏ hơn số chỗ đã đặt (" + bookedSeats
                            + ")");
        }

        schedule.setDepartureTime(request.departureTime());
        schedule.setArrivalTime(request.arrivalTime());
        schedule.setPriceAdult(request.priceAdult());
        schedule.setPriceChild(request.priceChild());
        schedule.setTotalSeats(request.totalSeats());
        schedule.setAvailableSeats(request.totalSeats() - bookedSeats);
        if (request.assignedGuideId() != null) {
            schedule.setAssignedGuideId(request.assignedGuideId());
        }

        TourScheduleEntity savedSchedule = tourScheduleRepository.save(schedule);
        TourEntity tour = schedule.getTour();
        initializeCollections(tour);
        TourDetailVm detailVm = tourMapper.toTourDetailVm(tour);
        saveOutboxEvent("TourUpdatedEvent", tourId.toString(), buildTourUpdatedPayload(tour, detailVm));
        return tourScheduleMapper.toVm(savedSchedule);
    }

    @Override
    @Transactional
    @CacheEvict(cacheNames = TourCacheConfig.CACHE_TOUR_DETAIL, allEntries = true)
    public void deleteSchedule(UUID tourId, UUID scheduleId) {
        log.info("Xóa lịch khởi hành ID: {} của Tour ID: {}", scheduleId, tourId);
        TourScheduleEntity schedule = tourScheduleRepository.findByIdWithLock(scheduleId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                        "Không tìm thấy lịch khởi hành ID: " + scheduleId));

        if (schedule.getTour() == null || !schedule.getTour().getId().equals(tourId)) {
            throw BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                    "Lịch khởi hành không thuộc Tour này");
        }

        if (schedule.getAvailableSeats() < schedule.getTotalSeats()) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Không thể xóa lịch khởi hành đã có khách đặt chỗ");
        }

        TourEntity tour = schedule.getTour();
        if (tour.getSchedules() != null) {
            tour.getSchedules().remove(schedule);
        }
        tourScheduleRepository.delete(schedule);
        initializeCollections(tour);
        TourDetailVm detailVm = tourMapper.toTourDetailVm(tour);
        saveOutboxEvent("TourUpdatedEvent", tourId.toString(), buildTourUpdatedPayload(tour, detailVm));
    }

    private void validateScheduleTimes(OffsetDateTime departureTime, OffsetDateTime arrivalTime) {
        if (departureTime == null || !departureTime.isAfter(OffsetDateTime.now())) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Thời gian khởi hành phải lớn hơn thời điểm hiện tại");
        }
        if (arrivalTime != null && !arrivalTime.isAfter(departureTime)) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Thời gian kết thúc phải sau thời gian khởi hành");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public TourScheduleVm getScheduleById(UUID scheduleId) {
        log.info("Tra cứu thông tin lịch khởi hành ID: {}", scheduleId);
        TourScheduleEntity schedule = tourScheduleRepository.findById(scheduleId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                        "Không tìm thấy lịch khởi hành ID: " + scheduleId));
        if (schedule.getTour() != null && schedule.getTour().getDestinations() != null) {
            schedule.getTour().getDestinations().size();
        }
        return tourScheduleMapper.toVm(schedule);
    }

    @Override
    @Transactional
    public TourScheduleVm assignGuide(UUID tourId, UUID scheduleId, UUID guideId) {
        log.info("Phân công HDV ID: {} cho lịch khởi hành ID: {} của Tour ID: {}", guideId, scheduleId, tourId);
        TourScheduleEntity schedule = tourScheduleRepository.findByIdWithLock(scheduleId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                        "Không tìm thấy lịch khởi hành ID: " + scheduleId));
        if (schedule.getTour() == null || !schedule.getTour().getId().equals(tourId)) {
            throw BusinessException.of(ErrorCode.TOUR_SCHEDULE_NOT_FOUND,
                    "Lịch khởi hành không thuộc Tour này");
        }
        schedule.setAssignedGuideId(guideId);
        TourScheduleEntity saved = tourScheduleRepository.save(schedule);
        if (saved.getTour() != null && saved.getTour().getDestinations() != null) {
            saved.getTour().getDestinations().size();
        }
        return tourScheduleMapper.toVm(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TourScheduleVm> getAssignedSchedulesForGuide(UUID guideId, boolean isAdmin) {
        List<TourScheduleEntity> schedules;
        if (isAdmin && guideId == null) {
            schedules = tourScheduleRepository.findAllAssignedWithTour();
        } else {
            if (guideId == null) {
                throw BusinessException.of(ErrorCode.UNAUTHORIZED, "Thiếu thông tin người dùng xác thực");
            }
            schedules = tourScheduleRepository.findByAssignedGuideIdWithTour(guideId);
        }
        return tourScheduleMapper.toVmList(schedules);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<TourVm> searchTours(TourSearchCriteria criteria) {
        log.info("Tìm kiếm Tour với từ khóa: '{}', trang: {}, kích thước: {}", criteria.keyword(), criteria.page(),
                criteria.size());

        TourSearchCriteria effectiveCriteria = isCurrentUserAdmin()
                ? criteria
                : new TourSearchCriteria(
                        criteria.keyword(),
                        criteria.destination(),
                        criteria.minPrice(),
                        criteria.maxPrice(),
                        TourStatus.PUBLISHED,
                        false,
                        criteria.page(),
                        criteria.size());

        Specification<TourEntity> spec = TourSpecification.filterByCriteria(effectiveCriteria);
        Pageable pageable = PageRequest.of(effectiveCriteria.page(), effectiveCriteria.size(), Sort.by("createdAt").descending());

        Page<TourEntity> tourPage = tourRepository.findAll(spec, pageable);
        return tourPage.map(tourMapper::toTourVm);
    }

    public boolean isCurrentUserAdmin() {
        String roles = UserContext.getUserRoles();
        if (roles == null || roles.isBlank()) {
            return false;
        }
        for (String role : roles.split(",")) {
            if ("ROLE_ADMIN".equals(role.trim())) {
                return true;
            }
        }
        return false;
    }

    private void initializeCollections(TourEntity tour) {
        if (tour == null)
            return;
        if (tour.getItineraries() != null)
            tour.getItineraries().size();
        if (tour.getSchedules() != null)
            tour.getSchedules().size();
        if (tour.getDestinations() != null)
            tour.getDestinations().size();
        if (tour.getImages() != null)
            tour.getImages().size();
    }

    private Map<String, Object> buildTourUpdatedPayload(TourEntity tour, TourDetailVm detailVm) {
        Map<String, Object> payload = new HashMap<>();
        if (tour == null)
            return payload;

        UUID resolvedId = detailVm != null && detailVm.tourId() != null ? detailVm.tourId() : tour.getId();
        payload.put("eventType", "TourUpdatedEvent");
        payload.put("tourId", resolvedId);
        payload.put("status", tour.getStatus() != null ? tour.getStatus().name() : "PUBLISHED");
        payload.put("code", detailVm != null && detailVm.code() != null ? detailVm.code() : tour.getCode());
        payload.put("title", detailVm != null && detailVm.title() != null ? detailVm.title() : tour.getTitle());
        payload.put("description",
                detailVm != null && detailVm.description() != null ? detailVm.description() : tour.getDescription());
        payload.put("departureLocation", detailVm != null && detailVm.departureLocation() != null
                ? detailVm.departureLocation()
                : TourMapper.resolveDepartureLocationStatic(tour));
        payload.put("transportation", detailVm != null && detailVm.transportation() != null
                ? detailVm.transportation()
                : TourMapper.resolveTransportationStatic(tour));
        payload.put("hotelName", detailVm != null && detailVm.hotelName() != null
                ? detailVm.hotelName()
                : TourMapper.resolveHotelNameStatic(tour));
        payload.put("hotelStarRating", detailVm != null && detailVm.hotelStarRating() != null
                ? detailVm.hotelStarRating()
                : TourMapper.resolveHotelStarRatingStatic(tour));
        payload.put("pickupLocation", detailVm != null && detailVm.pickupLocation() != null
                ? detailVm.pickupLocation()
                : TourMapper.resolvePickupLocationStatic(tour));
        payload.put("dropoffLocation", detailVm != null && detailVm.dropoffLocation() != null
                ? detailVm.dropoffLocation()
                : TourMapper.resolveDropoffLocationStatic(tour));

        if (tour.getDestinations() != null && !tour.getDestinations().isEmpty()) {
            String destStr = tour.getDestinations().stream()
                    .filter(Objects::nonNull)
                    .map(d -> d.getCity() != null ? d.getCity() : d.getName())
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.joining(", "));
            payload.put("destination", destStr);
        }

        if (tour.getSchedules() != null && !tour.getSchedules().isEmpty()) {
            BigDecimal minAdult = tour.getSchedules().stream()
                    .map(TourScheduleEntity::getPriceAdult)
                    .filter(Objects::nonNull)
                    .min(BigDecimal::compareTo)
                    .orElse(BigDecimal.ZERO);
            BigDecimal minChild = tour.getSchedules().stream()
                    .map(TourScheduleEntity::getPriceChild)
                    .filter(Objects::nonNull)
                    .min(BigDecimal::compareTo)
                    .orElse(BigDecimal.ZERO);
            payload.put("minPrice", minAdult);
            payload.put("priceChild", minChild);
        }

        if (tour.getDuration() != null) {
            Matcher m = DURATION_DAYS_PATTERN.matcher(tour.getDuration());
            if (m.find()) {
                payload.put("durationDays", Integer.parseInt(m.group(1)));
            }
        }

        if (tour.getItineraries() != null && !tour.getItineraries().isEmpty()) {
            List<Map<String, Object>> itinMaps = tour.getItineraries().stream()
                    .map(it -> {
                        Map<String, Object> m = new HashMap<>();
                        m.put("dayNumber", it.getDayNumber());
                        m.put("title", it.getTitle());
                        m.put("description", it.getContent());
                        return m;
                    })
                    .toList();
            payload.put("itineraries", itinMaps);
        }

        return payload;
    }

    private String trimOrNull(String s) {
        if (s == null || s.isBlank())
            return null;
        return s.trim();
    }

    private void saveOutboxEvent(String eventType, String aggregateId, Object payloadObj) {
        try {
            String payloadJson = objectMapper.writeValueAsString(payloadObj);
            OutboxEventEntity outboxEvent = OutboxEventEntity.builder()
                    .aggregateType("Tour")
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .payload(payloadJson)
                    .status(OutboxStatus.PENDING)
                    .build();
            outboxEventRepository.save(outboxEvent);
        } catch (JsonProcessingException e) {
            log.error("Lỗi đóng gói JSON cho Outbox Event: {}", e.getMessage(), e);
        }
    }
}
