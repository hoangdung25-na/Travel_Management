package com.travel.booking.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.booking.client.TourServiceClient;
import com.travel.booking.client.dto.TourScheduleResponse;
import com.travel.booking.constant.BookingStatus;
import com.travel.booking.constant.OutboxStatus;
import com.travel.booking.constant.PassengerType;
import com.travel.booking.dto.CancelBookingRequest;
import com.travel.booking.dto.CreateBookingRequest;
import com.travel.booking.dto.PassengerRequest;
import com.travel.booking.entity.Booking;
import com.travel.booking.entity.BookingPassenger;
import com.travel.booking.entity.BookingStatusHistory;
import com.travel.booking.entity.OutboxEventEntity;
import com.travel.booking.helper.BookingCodeGenerator;
import com.travel.booking.mapper.BookingMapper;
import com.travel.booking.repository.BookingRepository;
import com.travel.booking.repository.BookingStatusHistoryRepository;
import com.travel.booking.repository.OutboxEventRepository;
import com.travel.booking.service.BookingSagaStateDomainService;
import com.travel.booking.service.BookingService;
import com.travel.booking.viewmodel.BookingDetailVm;
import com.travel.booking.viewmodel.BookingStatusHistoryVm;
import com.travel.booking.viewmodel.BookingVm;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.security.context.UserContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.Period;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingServiceImpl implements BookingService {

    private static final int MAX_BOOKING_CODE_ATTEMPTS = 5;

    private final BookingRepository bookingRepository;
    private final BookingStatusHistoryRepository bookingStatusHistoryRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final BookingCodeGenerator bookingCodeGenerator;
    private final BookingSagaStateDomainService bookingSagaStateDomainService;
    private final TourServiceClient tourServiceClient;
    private final BookingMapper bookingMapper;
    private final ObjectMapper objectMapper;

    @Autowired(required = false)
    private TransactionTemplate transactionTemplate;

    @Value("${app.booking.hold-minutes:15}")
    private long holdMinutes = 15L;

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public BookingVm createBooking(UUID userId, CreateBookingRequest request) {
        log.info("Khởi tạo đơn đặt tour cho userId: {}, tourScheduleId: {}", userId, request.tourScheduleId());

        // 1. Validate nghiệp vụ hành khách trước khi gọi mạng
        validatePassengerComposition(request.passengers());

        // 2. Gọi HTTP sang tour-service NGOÀI @Transactional để không giữ DB connection trong lúc chờ mạng
        TourScheduleResponse scheduleInfo = tourServiceClient.getScheduleById(request.tourScheduleId());

        // 3. Chặn đặt lịch khởi hành đã qua thời điểm hiện tại
        if (scheduleInfo.departureTime() != null && !scheduleInfo.departureTime().isAfter(OffsetDateTime.now())) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Lịch khởi hành này đã qua thời gian xuất phát, không thể đặt tour");
        }

        // 4. Validate ngày sinh & độ tuổi hành khách tại ngày khởi hành
        validatePassengerAges(request.passengers(), scheduleInfo.departureTime());

        int occupiedSeats = countOccupiedSeatsFromRequests(request.passengers());
        if (scheduleInfo.availableSeats() != null && occupiedSeats > scheduleInfo.availableSeats()) {
            throw BusinessException.of(
                    ErrorCode.TOUR_SEATS_INSUFFICIENT,
                    "Số chỗ cần đặt (" + occupiedSeats + " ghế) vượt quá số chỗ còn trống (" + scheduleInfo.availableSeats() + " chỗ)"
            );
        }

        BigDecimal totalAmount = calculateTotalAmount(request, scheduleInfo);

        // 5. Mở DB Transaction ngắn gọn chỉ cho thao tác ghi Booking + History + Outbox
        if (transactionTemplate != null) {
            BookingVm result = transactionTemplate.execute(
                    status -> persistBookingTransaction(userId, request, scheduleInfo, occupiedSeats, totalAmount));
            if (result == null) {
                throw BusinessException.of(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể khởi tạo đơn đặt tour");
            }
            return result;
        }
        return persistBookingTransaction(userId, request, scheduleInfo, occupiedSeats, totalAmount);
    }

    private BookingVm persistBookingTransaction(
            UUID userId,
            CreateBookingRequest request,
            TourScheduleResponse scheduleInfo,
            int occupiedSeats,
            BigDecimal totalAmount
    ) {
        String bookingCode = generateUniqueBookingCode();

        String resolvedDeparture = hasText(scheduleInfo.departureLocation())
                ? scheduleInfo.departureLocation().trim()
                : "Hà Nội";

        String resolvedTransport = hasText(scheduleInfo.transportation())
                ? scheduleInfo.transportation().trim()
                : "Xe du lịch đời mới";

        String resolvedPickup = hasText(request.pickupLocation())
                ? request.pickupLocation().trim()
                : (hasText(scheduleInfo.pickupLocation())
                        ? scheduleInfo.pickupLocation()
                        : "Đón tại Sân bay / Trung tâm Thành phố (07:30)");

        String resolvedDropoff = hasText(scheduleInfo.dropoffLocation())
                ? scheduleInfo.dropoffLocation()
                : "Trả khách tại Sân bay / Điểm đón ban đầu";

        String resolvedHotel = hasText(scheduleInfo.hotelName())
                ? scheduleInfo.hotelName()
                : "Khách sạn & Resort Tiêu Chuẩn 4 Sao Trung Tâm";

        Integer resolvedHotelStar = (scheduleInfo.hotelStarRating() != null && scheduleInfo.hotelStarRating() > 0)
                ? scheduleInfo.hotelStarRating()
                : 4;

        String fallbackContactName = request.passengers().isEmpty()
                ? null
                : normalizeOptional(request.passengers().get(0).fullName());

        long effectiveHoldMinutes = holdMinutes > 0 ? holdMinutes : 15L;
        OffsetDateTime expiresAt = OffsetDateTime.now().plusMinutes(effectiveHoldMinutes);

        Booking booking = Booking.builder()
                .bookingCode(bookingCode)
                .userId(userId)
                .tourScheduleId(request.tourScheduleId())
                .tourId(scheduleInfo.tourId())
                .tourCode(scheduleInfo.tourCode())
                .tourTitle(scheduleInfo.tourTitle())
                .departureLocation(resolvedDeparture)
                .transportation(resolvedTransport)
                .departureTime(scheduleInfo.departureTime())
                .arrivalTime(scheduleInfo.arrivalTime())
                .hotelName(resolvedHotel)
                .hotelStarRating(resolvedHotelStar)
                .pickupLocation(resolvedPickup)
                .dropoffLocation(resolvedDropoff)
                .contactName(hasText(request.contactName()) ? request.contactName().trim() : fallbackContactName)
                .contactPhone(normalizeOptional(request.contactPhone()))
                .contactEmail(normalizeOptional(request.contactEmail()))
                .contactGender(normalizeOptional(request.contactGender()))
                .note(normalizeOptional(request.note()))
                .totalAmount(totalAmount)
                .status(BookingStatus.PENDING)
                .expiresAt(expiresAt)
                .build();

        for (PassengerRequest passengerReq : request.passengers()) {
            BigDecimal price = calculatePassengerPrice(passengerReq.passengerType(), scheduleInfo);
            BookingPassenger passenger = BookingPassenger.builder()
                    .fullName(passengerReq.fullName().trim())
                    .dateOfBirth(passengerReq.dateOfBirth())
                    .passengerType(passengerReq.passengerType())
                    .idCardNumber(normalizeOptional(passengerReq.idCardNumber()))
                    .gender(normalizeOptional(passengerReq.gender()))
                    .nationality(hasText(passengerReq.nationality()) ? passengerReq.nationality().trim() : "Việt Nam")
                    .price(price)
                    .build();
            booking.addPassenger(passenger);
        }

        // Lưu Booking + BookingPassenger xuống DB
        Booking savedBooking = bookingRepository.save(booking);

        // Ghi vết kiểm toán khởi tạo đơn vào bảng booking_status_history
        recordStatusHistory(
                savedBooking.getId(),
                null,
                savedBooking.getStatus(),
                userId,
                resolveCurrentActorRole(),
                "Khởi tạo đơn đặt tour trực tuyến (" + request.passengers().size() + " hành khách, " + occupiedSeats + " ghế)"
        );

        // Ghi bản tin Outbox Event trong cùng DB Transaction
        createAndSaveOutboxEvent("BookingCreatedEvent", savedBooking, occupiedSeats, null);

        log.info("Tạo thành công Booking ID: {}, Mã: {}, Số ghế giữ: {}, Tổng tiền: {}, Hết hạn lúc: {}",
                savedBooking.getId(), savedBooking.getBookingCode(), occupiedSeats, savedBooking.getTotalAmount(), expiresAt);
        return bookingMapper.toBookingVm(savedBooking);
    }

    @Override
    public Page<BookingVm> getMyBookings(UUID userId, Pageable pageable) {
        log.info("Lấy danh sách đơn đặt tour của userId: {}", userId);
        return bookingRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(booking -> {
                    enrichBookingWithScheduleDetailsIfNeeded(booking);
                    return bookingMapper.toBookingVm(booking);
                });
    }

    @Override
    public BookingDetailVm getBookingDetail(UUID userId, UUID bookingId) {
        log.info("Lấy chi tiết đơn đặt tour ID: {} cho userId: {}", bookingId, userId);
        Booking booking = bookingRepository.findByIdWithPassengers(bookingId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.BOOKING_NOT_FOUND, "Không tìm thấy đơn đặt tour với ID: " + bookingId));

        if (!booking.getUserId().equals(userId) && !isCurrentUserAdmin()) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "Bạn không có quyền truy cập thông tin đơn hàng này");
        }

        enrichBookingWithScheduleDetailsIfNeeded(booking);
        List<BookingStatusHistory> historyList = bookingStatusHistoryRepository.findByBookingIdOrderByChangedAtAsc(bookingId);
        return bookingMapper.toBookingDetailVmWithHistory(booking, historyList);
    }

    @Override
    public List<BookingStatusHistoryVm> getBookingHistory(UUID userId, UUID bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.BOOKING_NOT_FOUND, "Không tìm thấy đơn đặt tour với ID: " + bookingId));

        if (!booking.getUserId().equals(userId) && !isCurrentUserAdmin()) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "Bạn không có quyền xem lịch sử trạng thái đơn hàng này");
        }

        List<BookingStatusHistory> historyList = bookingStatusHistoryRepository.findByBookingIdOrderByChangedAtAsc(bookingId);
        return bookingMapper.toStatusHistoryVmList(historyList);
    }

    @Override
    @Transactional
    public BookingVm cancelBooking(UUID userId, UUID bookingId, CancelBookingRequest request) {
        log.info("Yêu cầu hủy đơn đặt tour ID: {}, Lý do: {}", bookingId, request.reason());
        Booking booking = bookingRepository.findByIdWithPassengersForUpdate(bookingId)
                .orElseThrow(() -> BusinessException.of(ErrorCode.BOOKING_NOT_FOUND, "Không tìm thấy đơn đặt tour với ID: " + bookingId));

        boolean adminAction = isCurrentUserAdmin();
        if (!booking.getUserId().equals(userId) && !adminAction) {
            throw BusinessException.of(ErrorCode.FORBIDDEN, "Bạn không có quyền hủy đơn hàng này");
        }

        BookingStatus previousStatus = booking.getStatus();
        if (adminAction) {
            bookingSagaStateDomainService.validateAndTransitionToCancelledByAdmin(booking);
        } else {
            bookingSagaStateDomainService.validateAndTransitionToCancelled(booking);
        }

        Booking updatedBooking = bookingRepository.save(booking);

        if (previousStatus != BookingStatus.CANCELLED) {
            recordStatusHistory(
                    updatedBooking.getId(),
                    previousStatus,
                    BookingStatus.CANCELLED,
                    userId,
                    adminAction ? "ROLE_ADMIN" : resolveCurrentActorRole(),
                    request.reason()
            );
            int seatsToRelease = countOccupiedSeatsFromEntities(updatedBooking.getPassengers());
            createAndSaveOutboxEvent("BookingCancelledEvent", updatedBooking, seatsToRelease, request.reason());
        }

        return bookingMapper.toBookingVm(updatedBooking);
    }

    @Override
    @Transactional(readOnly = true)
    public List<BookingDetailVm> getAllBookings() {
        log.info("Admin tra cứu toàn bộ danh sách đơn đặt tour");
        List<Booking> bookings = bookingRepository.findAll(Sort.by(Sort.Direction.DESC, "createdAt"));
        if (bookings.isEmpty()) {
            return List.of();
        }

        List<UUID> bookingIds = bookings.stream().map(Booking::getId).toList();
        Map<UUID, List<BookingStatusHistory>> historyByBookingId = bookingStatusHistoryRepository
                .findByBookingIdInOrderByChangedAtAsc(bookingIds)
                .stream()
                .collect(Collectors.groupingBy(BookingStatusHistory::getBookingId));

        return bookings.stream()
                .map(booking -> {
                    enrichBookingWithScheduleDetailsIfNeeded(booking);
                    List<BookingStatusHistory> history = historyByBookingId.getOrDefault(booking.getId(), Collections.emptyList());
                    return bookingMapper.toBookingDetailVmWithHistory(booking, history);
                })
                .toList();
    }

    public static int countOccupiedSeatsFromRequests(List<PassengerRequest> passengers) {
        if (passengers == null || passengers.isEmpty()) return 1;
        int seats = (int) passengers.stream()
                .filter(p -> p.passengerType() != PassengerType.INFANT)
                .count();
        return Math.max(1, seats);
    }

    public static int countOccupiedSeatsFromEntities(List<BookingPassenger> passengers) {
        if (passengers == null || passengers.isEmpty()) return 1;
        int seats = (int) passengers.stream()
                .filter(p -> p.getPassengerType() != PassengerType.INFANT)
                .count();
        return Math.max(1, seats);
    }

    private void validatePassengerComposition(List<PassengerRequest> passengers) {
        if (passengers == null || passengers.isEmpty()) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST, "Danh sách hành khách không được để trống");
        }
        long adultCount = passengers.stream()
                .filter(p -> p.passengerType() == PassengerType.ADULT)
                .count();
        long infantCount = passengers.stream()
                .filter(p -> p.passengerType() == PassengerType.INFANT)
                .count();

        if (adultCount < 1) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Đơn đặt tour bắt buộc phải có ít nhất 1 hành khách Người lớn (ADULT)");
        }
        if (infantCount > adultCount) {
            throw BusinessException.of(ErrorCode.BAD_REQUEST,
                    "Số lượng Em bé (INFANT) không được vượt quá số lượng Người lớn (ADULT) đi kèm");
        }
    }

    private void validatePassengerAges(List<PassengerRequest> passengers, OffsetDateTime departureTime) {
        LocalDate today = LocalDate.now();
        LocalDate referenceDate = departureTime != null ? departureTime.toLocalDate() : today;

        for (PassengerRequest p : passengers) {
            if (p.dateOfBirth() == null) {
                continue;
            }
            if (!p.dateOfBirth().isBefore(today)) {
                throw BusinessException.of(ErrorCode.BAD_REQUEST,
                        "Ngày sinh của hành khách " + p.fullName() + " phải nhỏ hơn ngày hiện tại");
            }
            int ageAtDeparture = Period.between(p.dateOfBirth(), referenceDate).getYears();
            if (p.passengerType() == PassengerType.INFANT && ageAtDeparture >= 2) {
                throw BusinessException.of(ErrorCode.BAD_REQUEST,
                        "Hành khách " + p.fullName() + " (" + ageAtDeparture + " tuổi) không đủ điều kiện chọn loại vé Em bé (dưới 2 tuổi)");
            }
            if (p.passengerType() == PassengerType.CHILD && (ageAtDeparture < 2 || ageAtDeparture >= 12)) {
                throw BusinessException.of(ErrorCode.BAD_REQUEST,
                        "Hành khách " + p.fullName() + " (" + ageAtDeparture + " tuổi) không đủ điều kiện chọn loại vé Trẻ em (từ 2 đến dưới 12 tuổi)");
            }
            if (p.passengerType() == PassengerType.ADULT && ageAtDeparture < 12) {
                throw BusinessException.of(ErrorCode.BAD_REQUEST,
                        "Hành khách " + p.fullName() + " (" + ageAtDeparture + " tuổi) chưa đủ 12 tuổi để chọn loại vé Người lớn");
            }
        }
    }

    private String generateUniqueBookingCode() {
        for (int attempt = 0; attempt < MAX_BOOKING_CODE_ATTEMPTS; attempt++) {
            String candidate = bookingCodeGenerator.generateCode();
            if (!bookingRepository.existsByBookingCode(candidate)) {
                return candidate;
            }
        }
        throw BusinessException.of(ErrorCode.CONFLICT, "Không thể sinh mã đơn đặt tour duy nhất, vui lòng thử lại");
    }

    private void recordStatusHistory(
            UUID bookingId,
            BookingStatus fromStatus,
            BookingStatus toStatus,
            UUID changedByUserId,
            String changedByRole,
            String reason
    ) {
        if (bookingId == null) return;
        BookingStatusHistory history = BookingStatusHistory.builder()
                .bookingId(bookingId)
                .fromStatus(fromStatus)
                .toStatus(toStatus)
                .changedByUserId(changedByUserId)
                .changedByRole(hasText(changedByRole) ? changedByRole : "ROLE_TOURIST")
                .reason(normalizeOptional(reason))
                .build();
        bookingStatusHistoryRepository.save(history);
    }

    private boolean isCurrentUserAdmin() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities() != null) {
            boolean matched = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
            if (matched) return true;
        }
        String roles = UserContext.getUserRoles();
        if (roles == null || roles.isBlank()) return false;
        for (String role : roles.split(",")) {
            String trimmed = role.trim();
            if ("ROLE_ADMIN".equals(trimmed) || "ADMIN".equals(trimmed)) {
                return true;
            }
        }
        return false;
    }

    private String resolveCurrentActorRole() {
        String roles = UserContext.getUserRoles();
        if (roles == null || roles.isBlank()) {
            return "ROLE_TOURIST";
        }
        if (roles.contains("ROLE_ADMIN") || roles.contains("ADMIN")) {
            return "ROLE_ADMIN";
        }
        if (roles.contains("ROLE_GUIDE") || roles.contains("GUIDE")) {
            return "ROLE_GUIDE";
        }
        return "ROLE_TOURIST";
    }

    private BigDecimal calculateTotalAmount(CreateBookingRequest request, TourScheduleResponse scheduleInfo) {
        BigDecimal total = BigDecimal.ZERO;
        for (PassengerRequest passenger : request.passengers()) {
            total = total.add(calculatePassengerPrice(passenger.passengerType(), scheduleInfo));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private void enrichBookingWithScheduleDetailsIfNeeded(Booking booking) {
        if (booking == null) return;
        boolean missingTourInfo = !hasText(booking.getTourTitle())
                || !hasText(booking.getDepartureLocation())
                || !hasText(booking.getTransportation())
                || !hasText(booking.getHotelName())
                || !hasText(booking.getPickupLocation())
                || !hasText(booking.getDropoffLocation());

        if (missingTourInfo && booking.getTourScheduleId() != null) {
            try {
                TourScheduleResponse scheduleInfo = tourServiceClient.getScheduleById(booking.getTourScheduleId());
                if (scheduleInfo != null) {
                    if (booking.getTourId() == null) booking.setTourId(scheduleInfo.tourId());
                    if (!hasText(booking.getTourCode())) booking.setTourCode(scheduleInfo.tourCode());
                    if (!hasText(booking.getTourTitle())) booking.setTourTitle(scheduleInfo.tourTitle());
                    if (!hasText(booking.getDepartureLocation())) {
                        booking.setDepartureLocation(scheduleInfo.departureLocation());
                    }
                    if (!hasText(booking.getTransportation())) {
                        booking.setTransportation(scheduleInfo.transportation());
                    }
                    if (booking.getDepartureTime() == null) booking.setDepartureTime(scheduleInfo.departureTime());
                    if (booking.getArrivalTime() == null) booking.setArrivalTime(scheduleInfo.arrivalTime());
                    if (!hasText(booking.getHotelName())) {
                        booking.setHotelName(scheduleInfo.hotelName());
                    }
                    if (booking.getHotelStarRating() == null) {
                        booking.setHotelStarRating(scheduleInfo.hotelStarRating());
                    }
                    if (!hasText(booking.getPickupLocation())) {
                        booking.setPickupLocation(scheduleInfo.pickupLocation());
                    }
                    if (!hasText(booking.getDropoffLocation())) {
                        booking.setDropoffLocation(scheduleInfo.dropoffLocation());
                    }
                }
            } catch (Exception ex) {
                log.debug("Không thể làm giàu thông tin schedule cho booking {}: {}", booking.getId(), ex.getMessage());
            }
        }

        if (!hasText(booking.getDepartureLocation())) {
            booking.setDepartureLocation("Hà Nội");
        }
        if (!hasText(booking.getTransportation())) {
            booking.setTransportation("Xe du lịch đời mới");
        }
        if (!hasText(booking.getHotelName())) {
            booking.setHotelName("Khách sạn & Resort Tiêu Chuẩn 4 Sao Trung Tâm");
        }
        if (booking.getHotelStarRating() == null || booking.getHotelStarRating() <= 0) {
            booking.setHotelStarRating(4);
        }
        if (!hasText(booking.getPickupLocation())) {
            booking.setPickupLocation("Sân bay / Nhà ga trung tâm hoặc Điểm hẹn Văn phòng Lữ hành (07:30)");
        }
        if (!hasText(booking.getDropoffLocation())) {
            booking.setDropoffLocation("Sân bay / Nhà ga trung tâm hoặc Điểm đón ban đầu theo yêu cầu");
        }
    }

    private BigDecimal calculatePassengerPrice(PassengerType passengerType, TourScheduleResponse scheduleInfo) {
        if (passengerType == PassengerType.CHILD) {
            BigDecimal childPrice = scheduleInfo.priceChild() != null
                    ? scheduleInfo.priceChild()
                    : scheduleInfo.priceAdult().multiply(new BigDecimal("0.75"));
            return childPrice.setScale(2, RoundingMode.HALF_UP);
        } else if (passengerType == PassengerType.INFANT) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return scheduleInfo.priceAdult().setScale(2, RoundingMode.HALF_UP);
    }

    private void createAndSaveOutboxEvent(String eventType, Booking booking, int occupiedSeats, String reason) {
        try {
            Map<String, Object> payloadMap = new HashMap<>();
            payloadMap.put("eventId", UUID.randomUUID().toString());
            payloadMap.put("eventType", eventType);
            payloadMap.put("occurredAt", OffsetDateTime.now().toString());
            payloadMap.put("bookingId", booking.getId());
            payloadMap.put("bookingCode", booking.getBookingCode());
            payloadMap.put("userId", booking.getUserId());
            payloadMap.put("scheduleId", booking.getTourScheduleId());
            payloadMap.put("tourScheduleId", booking.getTourScheduleId());
            payloadMap.put("requestedSeats", occupiedSeats);
            payloadMap.put("passengerCount", booking.getPassengers() != null ? booking.getPassengers().size() : occupiedSeats);
            payloadMap.put("totalPrice", booking.getTotalAmount());
            payloadMap.put("totalAmount", booking.getTotalAmount());
            payloadMap.put("status", booking.getStatus().name());
            if (hasText(reason)) {
                payloadMap.put("reason", reason.trim());
            }

            String payloadJson = objectMapper.writeValueAsString(payloadMap);

            OutboxEventEntity outboxEvent = OutboxEventEntity.builder()
                    .aggregateType("Booking")
                    .aggregateId(booking.getId().toString())
                    .eventType(eventType)
                    .payload(payloadJson)
                    .status(OutboxStatus.PENDING)
                    .build();

            outboxEventRepository.save(outboxEvent);
        } catch (JsonProcessingException e) {
            log.error("Lỗi serialize payload cho Outbox Event: {}", eventType, e);
            throw BusinessException.of(ErrorCode.INTERNAL_SERVER_ERROR, "Không thể tạo sự kiện Outbox cho đơn hàng");
        }
    }

    private boolean hasText(String s) {
        return s != null && !s.isBlank();
    }

    private String normalizeOptional(String s) {
        if (s == null || s.isBlank()) return null;
        return s.trim();
    }
}
