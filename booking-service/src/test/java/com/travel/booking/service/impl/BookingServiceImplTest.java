package com.travel.booking.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.booking.client.TourServiceClient;
import com.travel.booking.client.dto.TourScheduleResponse;
import com.travel.booking.constant.BookingStatus;
import com.travel.booking.constant.PassengerType;
import com.travel.booking.dto.CancelBookingRequest;
import com.travel.booking.dto.CreateBookingRequest;
import com.travel.booking.dto.PassengerRequest;
import com.travel.booking.entity.Booking;
import com.travel.booking.entity.BookingStatusHistory;
import com.travel.booking.entity.OutboxEventEntity;
import com.travel.booking.helper.BookingCodeGenerator;
import com.travel.booking.mapper.BookingMapper;
import com.travel.booking.repository.BookingRepository;
import com.travel.booking.repository.BookingStatusHistoryRepository;
import com.travel.booking.repository.OutboxEventRepository;
import com.travel.booking.service.BookingSagaStateDomainService;
import com.travel.booking.viewmodel.BookingDetailVm;
import com.travel.booking.viewmodel.BookingVm;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.common.security.context.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceImplTest {

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private BookingStatusHistoryRepository bookingStatusHistoryRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private BookingCodeGenerator bookingCodeGenerator;

    @Mock
    private TourServiceClient tourServiceClient;

    @Mock
    private BookingSagaStateDomainService bookingSagaStateDomainService;

    @Mock
    private BookingMapper bookingMapper;

    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private BookingServiceImpl bookingService;

    private UUID userId;
    private UUID scheduleId;
    private UUID bookingId;
    private Booking booking;

    @BeforeEach
    void setUp() {
        UserContext.clear();
        userId = UUID.randomUUID();
        scheduleId = UUID.randomUUID();
        bookingId = UUID.randomUUID();

        booking = Booking.builder()
                .id(bookingId)
                .bookingCode("BK20260819-A1B2")
                .userId(userId)
                .tourScheduleId(scheduleId)
                .totalAmount(new BigDecimal("8750000.00"))
                .status(BookingStatus.PENDING)
                .build();
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    @DisplayName("Tạo đơn đặt tour thành công, ghi lịch sử trạng thái PENDING và ghi Outbox Event nguyên tố")
    void createBooking_Success() throws Exception {
        PassengerRequest adultPassenger = new PassengerRequest("Nguyễn Văn A", LocalDate.of(1990, 1, 1),
                PassengerType.ADULT, "0912345678");
        PassengerRequest childPassenger = new PassengerRequest("Nguyễn Văn B", LocalDate.of(2015, 5, 5),
                PassengerType.CHILD, null);
        CreateBookingRequest request = new CreateBookingRequest(scheduleId, List.of(adultPassenger, childPassenger));

        TourScheduleResponse scheduleResponse = new TourScheduleResponse(
                scheduleId,
                new BigDecimal("5000000.00"),
                new BigDecimal("3750000.00"),
                20);

        BookingVm bookingVm = new BookingVm(
                bookingId,
                "BK20260819-A1B2",
                userId,
                scheduleId,
                new BigDecimal("8750000.00"),
                BookingStatus.PENDING,
                OffsetDateTime.now());

        when(tourServiceClient.getScheduleById(scheduleId)).thenReturn(scheduleResponse);
        when(bookingCodeGenerator.generateCode()).thenReturn("BK20260819-A1B2");
        when(bookingRepository.save(any(Booking.class))).thenReturn(booking);
        when(bookingStatusHistoryRepository.save(any(BookingStatusHistory.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(outboxEventRepository.save(any(OutboxEventEntity.class))).thenReturn(new OutboxEventEntity());
        when(bookingMapper.toBookingVm(any(Booking.class))).thenReturn(bookingVm);

        BookingVm result = bookingService.createBooking(userId, request);

        assertNotNull(result);
        assertEquals("BK20260819-A1B2", result.bookingCode());
        assertEquals(new BigDecimal("8750000.00"), result.totalAmount());
        verify(bookingRepository, times(1)).save(any(Booking.class));
        verify(bookingStatusHistoryRepository, times(1)).save(any(BookingStatusHistory.class));
        verify(outboxEventRepository, times(1)).save(any(OutboxEventEntity.class));
    }

    @Test
    @DisplayName("Tạo đơn với đầy đủ Thông tin liên hệ + Người lớn/Trẻ em/Em bé (0đ) và lưu đúng thông tin kiểm toán")
    void createBooking_WithContactAndInfantPricing_Success() throws Exception {
        PassengerRequest adult = PassengerRequest.builder()
                .fullName("Trần Minh Hoàng")
                .dateOfBirth(LocalDate.of(1992, 4, 10))
                .passengerType(PassengerType.ADULT)
                .idCardNumber("079092004567")
                .gender("MALE")
                .nationality("Việt Nam")
                .build();
        PassengerRequest infant = PassengerRequest.builder()
                .fullName("Trần Gia Bảo")
                .dateOfBirth(LocalDate.of(2025, 8, 1))
                .passengerType(PassengerType.INFANT)
                .gender("MALE")
                .build();

        CreateBookingRequest request = CreateBookingRequest.builder()
                .tourScheduleId(scheduleId)
                .passengers(List.of(adult, infant))
                .pickupLocation("19 Hoàng Việt, Tân Bình")
                .contactName("Trần Minh Hoàng")
                .contactPhone("0901234567")
                .contactEmail("hoang@example.com")
                .contactGender("MALE")
                .note("Có em bé đi kèm, cần ghế trẻ em")
                .build();

        TourScheduleResponse scheduleResponse = new TourScheduleResponse(
                scheduleId,
                new BigDecimal("990000.00"),
                new BigDecimal("750000.00"),
                1 // Chỉ còn 1 ghế trống, nhưng đoàn là 1 Người lớn + 1 Em bé (<2 tuổi, không
                  // chiếm ghế riêng) -> Vẫn đặt thành công!
        );

        when(tourServiceClient.getScheduleById(scheduleId)).thenReturn(scheduleResponse);
        when(bookingCodeGenerator.generateCode()).thenReturn("BK20261201-XY99");
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> {
            Booking saved = inv.getArgument(0);
            saved.setId(bookingId);
            return saved;
        });
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(bookingMapper.toBookingVm(any(Booking.class))).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            return BookingVm.builder()
                    .bookingId(b.getId())
                    .bookingCode(b.getBookingCode())
                    .contactName(b.getContactName())
                    .contactPhone(b.getContactPhone())
                    .contactEmail(b.getContactEmail())
                    .note(b.getNote())
                    .totalAmount(b.getTotalAmount())
                    .status(b.getStatus())
                    .build();
        });

        BookingVm result = bookingService.createBooking(userId, request);

        ArgumentCaptor<Booking> bookingCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(bookingCaptor.capture());
        Booking savedEntity = bookingCaptor.getValue();

        assertEquals(new BigDecimal("990000.00"), savedEntity.getTotalAmount());
        assertEquals("Trần Minh Hoàng", savedEntity.getContactName());
        assertEquals("0901234567", savedEntity.getContactPhone());
        assertEquals("hoang@example.com", savedEntity.getContactEmail());
        assertEquals("Có em bé đi kèm, cần ghế trẻ em", savedEntity.getNote());
        assertEquals(2, savedEntity.getPassengers().size());
        assertEquals(0, BigDecimal.ZERO.compareTo(savedEntity.getPassengers().get(1).getPrice()));
        assertEquals("Việt Nam", savedEntity.getPassengers().get(1).getNationality());

        ArgumentCaptor<BookingStatusHistory> historyCaptor = ArgumentCaptor.forClass(BookingStatusHistory.class);
        verify(bookingStatusHistoryRepository).save(historyCaptor.capture());
        assertNull(historyCaptor.getValue().getFromStatus());
        assertEquals(BookingStatus.PENDING, historyCaptor.getValue().getToStatus());
        assertEquals(userId, historyCaptor.getValue().getChangedByUserId());
        assertEquals(new BigDecimal("990000.00"), result.totalAmount());
    }

    @Test
    @DisplayName("Chặn đặt tour khi số hành khách vượt quá số chỗ còn trống (TOUR_SEATS_INSUFFICIENT)")
    void createBooking_ExceedsAvailableSeats_ThrowsException() {
        PassengerRequest p1 = new PassengerRequest("Khách 1", null, PassengerType.ADULT, null);
        PassengerRequest p2 = new PassengerRequest("Khách 2", null, PassengerType.ADULT, null);
        PassengerRequest p3 = new PassengerRequest("Khách 3", null, PassengerType.CHILD, null);
        CreateBookingRequest request = new CreateBookingRequest(scheduleId, List.of(p1, p2, p3));

        TourScheduleResponse scheduleResponse = new TourScheduleResponse(
                scheduleId,
                new BigDecimal("1000000.00"),
                new BigDecimal("800000.00"),
                2);

        when(tourServiceClient.getScheduleById(scheduleId)).thenReturn(scheduleResponse);

        BusinessException ex = assertThrows(BusinessException.class,
                () -> bookingService.createBooking(userId, request));
        assertEquals(ErrorCode.TOUR_SEATS_INSUFFICIENT, ex.getErrorCode());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    @DisplayName("Lấy chi tiết đơn hàng thành công khi người dùng là chủ sở hữu đơn hàng")
    void getBookingDetail_OwnerAccess_Success() {
        BookingDetailVm detailVm = new BookingDetailVm(
                bookingId,
                "BK20260819-A1B2",
                userId,
                scheduleId,
                new BigDecimal("8750000.00"),
                BookingStatus.PENDING,
                List.of(),
                OffsetDateTime.now(),
                OffsetDateTime.now());

        when(bookingRepository.findByIdWithPassengers(bookingId)).thenReturn(Optional.of(booking));
        when(bookingStatusHistoryRepository.findByBookingIdOrderByChangedAtAsc(bookingId)).thenReturn(List.of());
        when(bookingMapper.toBookingDetailVmWithHistory(eq(booking), any())).thenReturn(detailVm);

        BookingDetailVm result = bookingService.getBookingDetail(userId, bookingId);

        assertNotNull(result);
        assertEquals(bookingId, result.bookingId());
        assertEquals(userId, result.userId());
    }

    @Test
    @DisplayName("Ném ngoại lệ FORBIDDEN khi xem chi tiết đơn hàng không thuộc về mình (và không phải Admin)")
    void getBookingDetail_NotOwner_ThrowsForbiddenException() {
        UUID otherUserId = UUID.randomUUID();
        when(bookingRepository.findByIdWithPassengers(bookingId)).thenReturn(Optional.of(booking));

        BusinessException exception = assertThrows(BusinessException.class,
                () -> bookingService.getBookingDetail(otherUserId, bookingId));

        assertEquals(ErrorCode.FORBIDDEN, exception.getErrorCode());
    }

    @Test
    @DisplayName("Hủy đơn hàng thành công bởi Khách hàng và ghi lịch sử trạng thái + Outbox event")
    void cancelBooking_OwnerAccess_Success() throws Exception {
        CancelBookingRequest request = new CancelBookingRequest("Đổi lịch trình cá nhân");
        BookingVm cancelledVm = new BookingVm(
                bookingId,
                "BK20260819-A1B2",
                userId,
                scheduleId,
                new BigDecimal("8750000.00"),
                BookingStatus.CANCELLED,
                OffsetDateTime.now());

        when(bookingRepository.findByIdWithPassengersForUpdate(bookingId)).thenReturn(Optional.of(booking));
        doAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setStatus(BookingStatus.CANCELLED);
            return null;
        }).when(bookingSagaStateDomainService).validateAndTransitionToCancelled(booking);
        when(bookingRepository.save(booking)).thenReturn(booking);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(outboxEventRepository.save(any(OutboxEventEntity.class))).thenReturn(new OutboxEventEntity());
        when(bookingMapper.toBookingVm(booking)).thenReturn(cancelledVm);

        BookingVm result = bookingService.cancelBooking(userId, bookingId, request);

        assertNotNull(result);
        assertEquals(BookingStatus.CANCELLED, result.status());
        verify(bookingSagaStateDomainService, times(1)).validateAndTransitionToCancelled(booking);
        verify(bookingStatusHistoryRepository, times(1)).save(any(BookingStatusHistory.class));
        verify(outboxEventRepository, times(1)).save(any(OutboxEventEntity.class));
    }

    @Test
    @DisplayName("Admin hoàn tiền & hủy đơn CONFIRMED của khách thành công, ghi rõ vết ROLE_ADMIN trong lịch sử")
    void cancelBooking_AdminRefundOnConfirmedBooking_RecordsAdminHistory() throws Exception {
        UUID adminId = UUID.randomUUID();
        UserContext.setUserId(adminId.toString());
        UserContext.setUserRoles("ROLE_ADMIN");
        booking.setStatus(BookingStatus.CONFIRMED);

        CancelBookingRequest request = new CancelBookingRequest("Hoàn tiền Admin: Lịch bay thay đổi");
        when(bookingRepository.findByIdWithPassengersForUpdate(bookingId)).thenReturn(Optional.of(booking));
        doAnswer(inv -> {
            Booking b = inv.getArgument(0);
            b.setStatus(BookingStatus.CANCELLED);
            return null;
        }).when(bookingSagaStateDomainService).validateAndTransitionToCancelledByAdmin(booking);
        when(bookingRepository.save(booking)).thenReturn(booking);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(outboxEventRepository.save(any(OutboxEventEntity.class))).thenReturn(new OutboxEventEntity());
        when(bookingMapper.toBookingVm(booking)).thenReturn(BookingVm.builder()
                .bookingId(bookingId)
                .status(BookingStatus.CANCELLED)
                .build());

        BookingVm result = bookingService.cancelBooking(adminId, bookingId, request);

        assertEquals(BookingStatus.CANCELLED, result.status());
        ArgumentCaptor<BookingStatusHistory> historyCaptor = ArgumentCaptor.forClass(BookingStatusHistory.class);
        verify(bookingStatusHistoryRepository).save(historyCaptor.capture());
        assertEquals(BookingStatus.CONFIRMED, historyCaptor.getValue().getFromStatus());
        assertEquals(BookingStatus.CANCELLED, historyCaptor.getValue().getToStatus());
        assertEquals("ROLE_ADMIN", historyCaptor.getValue().getChangedByRole());
        assertEquals(adminId, historyCaptor.getValue().getChangedByUserId());
    }

    @Test
    @DisplayName("getBookingDetail - Tự động bổ sung (enrich) thông tin Khách sạn và Điểm đón/trả từ tour-service cho đơn đặt tour")
    void getBookingDetail_EnrichesHotelAndPickupDropoffDetails() {
        UUID tourId = UUID.randomUUID();
        TourScheduleResponse richSchedule = new TourScheduleResponse(
                scheduleId,
                new BigDecimal("4500000.00"),
                new BigDecimal("3150000.00"),
                15,
                OffsetDateTime.now().plusDays(7),
                OffsetDateTime.now().plusDays(10),
                tourId,
                "TOUR-DN-3N2D",
                "Tour Khám Phá Đà Nẵng - Hội An 3N2Đ",
                "Khách sạn Mường Thanh Luxury Đà Nẵng 4 Sao",
                4,
                "Sân bay Quốc tế Đà Nẵng (07:30)",
                "Sân bay Quốc tế Đà Nẵng");

        when(bookingRepository.findByIdWithPassengers(bookingId)).thenReturn(Optional.of(booking));
        when(bookingStatusHistoryRepository.findByBookingIdOrderByChangedAtAsc(bookingId)).thenReturn(List.of());
        when(tourServiceClient.getScheduleById(scheduleId)).thenReturn(richSchedule);
        when(bookingMapper.toBookingDetailVmWithHistory(any(Booking.class), any())).thenAnswer(inv -> {
            Booking b = inv.getArgument(0);
            return BookingDetailVm.builder()
                    .bookingId(b.getId())
                    .bookingCode(b.getBookingCode())
                    .userId(b.getUserId())
                    .tourScheduleId(b.getTourScheduleId())
                    .tourId(b.getTourId())
                    .tourCode(b.getTourCode())
                    .tourTitle(b.getTourTitle())
                    .hotelName(b.getHotelName())
                    .hotelStarRating(b.getHotelStarRating())
                    .pickupLocation(b.getPickupLocation())
                    .dropoffLocation(b.getDropoffLocation())
                    .totalAmount(b.getTotalAmount())
                    .status(b.getStatus())
                    .passengers(List.of())
                    .statusHistory(List.of())
                    .build();
        });

        BookingDetailVm detail = bookingService.getBookingDetail(userId, bookingId);

        assertNotNull(detail);
        assertEquals("Tour Khám Phá Đà Nẵng - Hội An 3N2Đ", detail.tourTitle());
        assertEquals("Khách sạn Mường Thanh Luxury Đà Nẵng 4 Sao", detail.hotelName());
        assertEquals(4, detail.hotelStarRating());
        assertEquals("Sân bay Quốc tế Đà Nẵng (07:30)", detail.pickupLocation());
        assertEquals("Sân bay Quốc tế Đà Nẵng", detail.dropoffLocation());
    }
}
