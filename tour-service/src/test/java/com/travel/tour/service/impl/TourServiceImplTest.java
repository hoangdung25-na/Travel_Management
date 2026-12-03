package com.travel.tour.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.travel.common.core.exception.BusinessException;
import com.travel.common.core.exception.ErrorCode;
import com.travel.tour.constant.TourStatus;
import com.travel.tour.dto.CreateItineraryRequest;
import com.travel.tour.dto.CreateScheduleRequest;
import com.travel.tour.dto.CreateTourRequest;
import com.travel.tour.dto.UpdateScheduleRequest;
import com.travel.tour.dto.UpdateTourRequest;
import com.travel.tour.entity.ItineraryEntity;
import com.travel.tour.entity.OutboxEventEntity;
import com.travel.tour.entity.TourEntity;
import com.travel.tour.entity.TourScheduleEntity;
import com.travel.tour.mapper.TourMapper;
import com.travel.tour.mapper.TourScheduleMapper;
import com.travel.tour.repository.DestinationRepository;
import com.travel.tour.repository.OutboxEventRepository;
import com.travel.tour.repository.TourRepository;
import com.travel.tour.repository.TourScheduleRepository;
import com.travel.tour.viewmodel.TourDetailVm;
import com.travel.tour.viewmodel.TourScheduleVm;
import com.travel.tour.viewmodel.TourVm;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TourServiceImplTest {

    @Mock
    private TourRepository tourRepository;
    @Mock
    private TourScheduleRepository tourScheduleRepository;
    @Mock
    private DestinationRepository destinationRepository;
    @Mock
    private OutboxEventRepository outboxEventRepository;
    @Mock
    private TourMapper tourMapper;
    @Mock
    private TourScheduleMapper tourScheduleMapper;
    @Mock
    private ObjectMapper objectMapper;

    @InjectMocks
    private TourServiceImpl tourService;

    private UUID tourId;
    private TourEntity tourEntity;
    private TourDetailVm tourDetailVm;
    private TourVm tourVm;

    @BeforeEach
    void setUp() {
        tourId = UUID.randomUUID();

        tourEntity = TourEntity.builder()
                .id(tourId)
                .code("TOUR-SAPA-01")
                .title("Tour Du Lịch Sapa")
                .description("Hành trình khám phá Tây Bắc")
                .status(TourStatus.DRAFT)
                .build();

        tourDetailVm = TourDetailVm.builder()
                .tourId(tourId)
                .code("TOUR-SAPA-01")
                .title("Tour Du Lịch Sapa")
                .status(TourStatus.DRAFT)
                .build();

        tourVm = TourVm.builder()
                .tourId(tourId)
                .code("TOUR-SAPA-01")
                .title("Tour Du Lịch Sapa")
                .build();
    }

    @Test
    @DisplayName("createTour - Tạo Tour thành công và tự động lưu bản tin Outbox Event")
    void createTour_Success() throws Exception {
        // Given
        CreateTourRequest request = CreateTourRequest.builder()
                .code("TOUR-SAPA-01")
                .title("Tour Du Lịch Sapa")
                .description("Hành trình khám phá Tây Bắc")
                .itineraries(Collections.emptyList())
                .destinationIds(Collections.emptySet())
                .build();

        when(tourRepository.existsByCode("TOUR-SAPA-01")).thenReturn(false);
        when(tourMapper.toEntity(request)).thenReturn(tourEntity);
        when(tourRepository.save(any(TourEntity.class))).thenReturn(tourEntity);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(tourMapper.toTourDetailVm(tourEntity)).thenReturn(tourDetailVm);

        // When
        TourDetailVm result = tourService.createTour(request);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.code()).isEqualTo("TOUR-SAPA-01");
        verify(tourRepository, times(1)).existsByCode("TOUR-SAPA-01");
        verify(tourRepository, times(1)).save(any(TourEntity.class));
        verify(outboxEventRepository, times(1)).save(any(OutboxEventEntity.class));
    }

    @Test
    @DisplayName("createTour - Thất bại khi mã Tour bị trùng lặp (Quăng TOUR_CODE_EXISTS)")
    void createTour_DuplicateCode_ThrowsException() {
        // Given
        CreateTourRequest request = CreateTourRequest.builder()
                .code("TOUR-SAPA-01")
                .title("Tour Du Lịch Sapa")
                .build();

        when(tourRepository.existsByCode("TOUR-SAPA-01")).thenReturn(true);

        // When & Then
        assertThatThrownBy(() -> tourService.createTour(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Mã Tour đã tồn tại trong hệ thống")
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TOUR_CODE_EXISTS);

        verify(tourRepository, never()).save(any());
        verify(outboxEventRepository, never()).save(any());
    }

    @Test
    @DisplayName("getTourById - Trả về chi tiết Tour thành công khi ID hợp lệ")
    void getTourById_Success() {
        // Given
        tourEntity.setStatus(TourStatus.PUBLISHED);
        when(tourRepository.findById(tourId)).thenReturn(Optional.of(tourEntity));
        when(tourMapper.toTourDetailVm(tourEntity)).thenReturn(tourDetailVm);

        // When
        TourDetailVm result = tourService.getTourById(tourId);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.tourId()).isEqualTo(tourId);
        verify(tourRepository, times(1)).findById(tourId);
    }

    @Test
    @DisplayName("getTourById - Thất bại khi không tìm thấy Tour (Quăng TOUR_NOT_FOUND)")
    void getTourById_NotFound_ThrowsException() {
        // Given
        when(tourRepository.findById(tourId)).thenReturn(Optional.empty());

        // When & Then
        assertThatThrownBy(() -> tourService.getTourById(tourId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Không tìm thấy Tour với ID")
                .extracting(ex -> ((BusinessException) ex).getErrorCode())
                .isEqualTo(ErrorCode.TOUR_NOT_FOUND);
    }

    @Test
    @DisplayName("addSchedule - Thêm lịch khởi hành cho Tour thành công")
    void addSchedule_Success() throws Exception {
        // Given
        CreateScheduleRequest scheduleReq = CreateScheduleRequest.builder()
                .departureTime(OffsetDateTime.now().plusDays(10))
                .arrivalTime(OffsetDateTime.now().plusDays(15))
                .priceAdult(BigDecimal.valueOf(5000000))
                .priceChild(BigDecimal.valueOf(2500000))
                .totalSeats(20)
                .build();

        TourScheduleEntity scheduleEntity = TourScheduleEntity.builder()
                .id(UUID.randomUUID())
                .tour(tourEntity)
                .totalSeats(20)
                .availableSeats(20)
                .build();

        TourScheduleVm scheduleVm = TourScheduleVm.builder()
                .id(scheduleEntity.getId())
                .totalSeats(20)
                .availableSeats(20)
                .build();

        when(tourRepository.findById(tourId)).thenReturn(Optional.of(tourEntity));
        when(tourScheduleMapper.toEntity(scheduleReq)).thenReturn(scheduleEntity);
        when(tourScheduleRepository.save(any(TourScheduleEntity.class))).thenReturn(scheduleEntity);
        when(tourScheduleMapper.toVm(scheduleEntity)).thenReturn(scheduleVm);
        when(tourMapper.toTourDetailVm(tourEntity)).thenReturn(tourDetailVm);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");

        // When
        TourScheduleVm result = tourService.addSchedule(tourId, scheduleReq);

        // Then
        assertThat(result).isNotNull();
        assertThat(result.totalSeats()).isEqualTo(20);
        verify(tourScheduleRepository, times(1)).save(any(TourScheduleEntity.class));
        verify(outboxEventRepository, times(1)).save(any(OutboxEventEntity.class));
    }

    @Test
    @DisplayName("TourMapper Static Helpers - Chỉ trả về dữ liệu thật từ DB, không bịa đặt khách sạn/điểm đón")
    void tourMapperHelpers_ResolveRealDataWithoutFabrication() {
        TourEntity emptyFieldsTour = TourEntity.builder()
                .title("Tour Khám Phá Đà Nẵng - Bà Nà Hills - Hội An 3N2Đ")
                .build();

        assertThat(TourMapper.resolveHotelNameStatic(emptyFieldsTour)).isNull();
        assertThat(TourMapper.resolveHotelStarRatingStatic(emptyFieldsTour)).isNull();
        assertThat(TourMapper.resolvePickupLocationStatic(emptyFieldsTour)).isNull();
        assertThat(TourMapper.resolveDropoffLocationStatic(emptyFieldsTour)).isNull();
        assertThat(TourMapper.resolveDepartureLocationStatic(emptyFieldsTour)).isNull();
        assertThat(TourMapper.resolveTransportationStatic(emptyFieldsTour)).isNull();
        assertThat(TourMapper.resolveMapLocationStatic(emptyFieldsTour)).isNull();
        assertThat(TourMapper.resolveIncludedServicesStatic(emptyFieldsTour)).isEmpty();
        assertThat(TourMapper.resolveExcludedServicesStatic(emptyFieldsTour)).isEmpty();

        // Khi đã có dữ liệu rõ ràng trong DB thì trả đúng dữ liệu DB đã trim
        TourEntity customTour = TourEntity.builder()
                .title("Tour Đặc Biệt")
                .departureLocation("  Hà Nội ")
                .transportation(" Vietnam Airlines ")
                .hotelName("InterContinental Resort 5 Sao")
                .hotelStarRating(5)
                .pickupLocation("Nhà Hát Lớn Lúc 06:00")
                .dropoffLocation("Sân bay Quốc tế")
                .mapLocation("Bán đảo Sơn Trà, Đà Nẵng")
                .includedServices("Vé máy bay khứ hồi\nĂn sáng buffet")
                .excludedServices("Chi phí cá nhân")
                .build();

        assertThat(TourMapper.resolveDepartureLocationStatic(customTour)).isEqualTo("Hà Nội");
        assertThat(TourMapper.resolveTransportationStatic(customTour)).isEqualTo("Vietnam Airlines");
        assertThat(TourMapper.resolveHotelNameStatic(customTour)).isEqualTo("InterContinental Resort 5 Sao");
        assertThat(TourMapper.resolveHotelStarRatingStatic(customTour)).isEqualTo(5);
        assertThat(TourMapper.resolvePickupLocationStatic(customTour)).isEqualTo("Nhà Hát Lớn Lúc 06:00");
        assertThat(TourMapper.resolveDropoffLocationStatic(customTour)).isEqualTo("Sân bay Quốc tế");
        assertThat(TourMapper.resolveMapLocationStatic(customTour)).isEqualTo("Bán đảo Sơn Trà, Đà Nẵng");
        assertThat(TourMapper.resolveIncludedServicesStatic(customTour))
                .containsExactly("Vé máy bay khứ hồi", "Ăn sáng buffet");
        assertThat(TourMapper.resolveExcludedServicesStatic(customTour))
                .containsExactly("Chi phí cá nhân");
    }

    @Test
    @DisplayName("updateTour - Cập nhật lịch trình từng ngày, khách sạn, điểm đón/trả và mapLocation")
    void updateTour_UpdatesItinerariesAndLogisticsFields() throws Exception {
        tourEntity.setItineraries(new java.util.ArrayList<>(java.util.List.of(
                ItineraryEntity.builder().dayNumber(1).title("Ngày cũ").content("Nội dung cũ").tour(tourEntity).build()
        )));

        UpdateTourRequest request = UpdateTourRequest.builder()
                .title("Tour Đà Nẵng 3N2Đ Cao Cấp")
                .description("Mô tả mới chi tiết hơn")
                .status(TourStatus.PUBLISHED)
                .hotelName("Mường Thanh Luxury Đà Nẵng")
                .hotelStarRating(5)
                .pickupLocation("Sân bay Đà Nẵng (07:30)")
                .dropoffLocation("Sân bay Đà Nẵng (17:00)")
                .mapLocation("Cầu Rồng, Đà Nẵng, Việt Nam")
                .itineraries(java.util.List.of(
                        CreateItineraryRequest.builder().dayNumber(1).title("Ngày 1: Sơn Trà").content("Sáng: Đón khách").build(),
                        CreateItineraryRequest.builder().dayNumber(2).title("Ngày 2: Bà Nà Hills").content("Sáng: Cáp treo").build()
                ))
                .build();

        when(tourRepository.findById(tourId)).thenReturn(Optional.of(tourEntity));
        when(tourRepository.save(any(TourEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tourMapper.toTourDetailVm(any(TourEntity.class))).thenReturn(tourDetailVm);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");

        TourDetailVm result = tourService.updateTour(tourId, request);

        assertThat(result).isNotNull();
        assertThat(tourEntity.getHotelName()).isEqualTo("Mường Thanh Luxury Đà Nẵng");
        assertThat(tourEntity.getHotelStarRating()).isEqualTo(5);
        assertThat(tourEntity.getPickupLocation()).isEqualTo("Sân bay Đà Nẵng (07:30)");
        assertThat(tourEntity.getMapLocation()).isEqualTo("Cầu Rồng, Đà Nẵng, Việt Nam");
        assertThat(tourEntity.getItineraries()).hasSize(2);
        assertThat(tourEntity.getItineraries().get(0).getTitle()).isEqualTo("Ngày 1: Sơn Trà");
        assertThat(tourEntity.getItineraries().get(1).getDayNumber()).isEqualTo(2);
        verify(outboxEventRepository, times(1)).save(any(OutboxEventEntity.class));
    }

    @Test
    @DisplayName("updateSchedule - Cập nhật lịch khởi hành và tính lại số chỗ trống theo số chỗ đã đặt")
    void updateSchedule_AdjustsAvailableSeatsProportionally() throws Exception {
        UUID scheduleId = UUID.randomUUID();
        TourScheduleEntity existingSchedule = TourScheduleEntity.builder()
                .id(scheduleId)
                .tour(tourEntity)
                .totalSeats(20)
                .availableSeats(15) // 5 chỗ đã được đặt
                .build();

        UpdateScheduleRequest request = UpdateScheduleRequest.builder()
                .departureTime(OffsetDateTime.now().plusDays(10))
                .arrivalTime(OffsetDateTime.now().plusDays(13))
                .priceAdult(BigDecimal.valueOf(6000000))
                .priceChild(BigDecimal.valueOf(4000000))
                .totalSeats(30)
                .build();

        when(tourScheduleRepository.findByIdWithLock(scheduleId)).thenReturn(Optional.of(existingSchedule));
        when(tourScheduleRepository.save(any(TourScheduleEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tourScheduleMapper.toVm(any(TourScheduleEntity.class))).thenReturn(
                TourScheduleVm.builder().id(scheduleId).totalSeats(30).availableSeats(25).build()
        );
        when(tourMapper.toTourDetailVm(tourEntity)).thenReturn(tourDetailVm);
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");

        TourScheduleVm result = tourService.updateSchedule(tourId, scheduleId, request);

        assertThat(existingSchedule.getTotalSeats()).isEqualTo(30);
        assertThat(existingSchedule.getAvailableSeats()).isEqualTo(25);
        assertThat(result.availableSeats()).isEqualTo(25);
        verify(outboxEventRepository, times(1)).save(any(OutboxEventEntity.class));
    }

    @Test
    @DisplayName("updateSchedule - Từ chối khi giảm tổng số chỗ nhỏ hơn số chỗ khách đã đặt")
    void updateSchedule_ThrowsWhenNewTotalSeatsLessThanBooked() {
        UUID scheduleId = UUID.randomUUID();
        TourScheduleEntity existingSchedule = TourScheduleEntity.builder()
                .id(scheduleId)
                .tour(tourEntity)
                .totalSeats(20)
                .availableSeats(10) // 10 chỗ đã đặt
                .build();

        UpdateScheduleRequest request = UpdateScheduleRequest.builder()
                .departureTime(OffsetDateTime.now().plusDays(10))
                .arrivalTime(OffsetDateTime.now().plusDays(13))
                .priceAdult(BigDecimal.valueOf(6000000))
                .priceChild(BigDecimal.valueOf(4000000))
                .totalSeats(8)
                .build();

        when(tourScheduleRepository.findByIdWithLock(scheduleId)).thenReturn(Optional.of(existingSchedule));

        assertThatThrownBy(() -> tourService.updateSchedule(tourId, scheduleId, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("không được nhỏ hơn số chỗ đã đặt");
    }

    @Test
    @DisplayName("deleteSchedule - Từ chối xóa lịch khởi hành đã có khách đặt chỗ")
    void deleteSchedule_ThrowsWhenSeatsAlreadyBooked() {
        UUID scheduleId = UUID.randomUUID();
        TourScheduleEntity existingSchedule = TourScheduleEntity.builder()
                .id(scheduleId)
                .tour(tourEntity)
                .totalSeats(20)
                .availableSeats(18) // 2 chỗ đã đặt
                .build();

        when(tourScheduleRepository.findByIdWithLock(scheduleId)).thenReturn(Optional.of(existingSchedule));

        assertThatThrownBy(() -> tourService.deleteSchedule(tourId, scheduleId))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("đã có khách đặt chỗ");

        verify(tourScheduleRepository, never()).delete(any());
    }
}
