package com.travel.booking;

import com.travel.booking.client.TourServiceClient;
import com.travel.booking.client.dto.TourScheduleResponse;
import com.travel.booking.constant.BookingStatus;
import com.travel.booking.constant.PassengerType;
import com.travel.booking.dto.CheckInPassengerRequest;
import com.travel.booking.dto.CreateBookingRequest;
import com.travel.booking.dto.PassengerRequest;
import com.travel.booking.entity.Booking;
import com.travel.booking.repository.BookingRepository;
import com.travel.booking.repository.OutboxEventRepository;
import com.travel.booking.scheduler.BookingExpiryScheduler;
import com.travel.booking.service.BookingSagaStateDomainService;
import com.travel.booking.service.BookingService;
import com.travel.booking.viewmodel.BookingVm;
import com.travel.booking.viewmodel.GuidePassengerVm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * End-to-End Integration Test trên PostgreSQL + Kafka thật (Testcontainers):
 * Kiểm chứng Flyway V1-V3, tạo đơn + Outbox, chuyển trạng thái Saga, hết hạn
 * giữ chỗ và điểm danh HDV.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
class BookingSagaIT {

        @Container
        static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(DockerImageName.parse("postgres:16-alpine"))
                        .withDatabaseName("db_travel_booking_it")
                        .withUsername("postgres")
                        .withPassword("postgrespassword");

        @Container
        static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.1"));

        @DynamicPropertySource
        static void configureProperties(DynamicPropertyRegistry registry) {
                registry.add("spring.datasource.url", postgres::getJdbcUrl);
                registry.add("spring.datasource.username", postgres::getUsername);
                registry.add("spring.datasource.password", postgres::getPassword);
                registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
                registry.add("spring.task.scheduling.enabled", () -> "false");
        }

        @Autowired
        private BookingService bookingService;

        @Autowired
        private BookingSagaStateDomainService sagaDomainService;

        @Autowired
        private BookingExpiryScheduler expiryScheduler;

        @Autowired
        private BookingRepository bookingRepository;

        @Autowired
        private OutboxEventRepository outboxEventRepository;

        @MockBean
        private TourServiceClient tourServiceClient;

        @Test
        void fullBookingSaga_CreateConfirmCheckInAndExpiry_PersistsCleanlyInPostgres() {
                UUID scheduleId = UUID.randomUUID();
                UUID guideId = UUID.randomUUID();
                UUID touristId = UUID.randomUUID();

                when(tourServiceClient.getScheduleById(scheduleId)).thenReturn(
                                new TourScheduleResponse(
                                                scheduleId,
                                                new BigDecimal("3500000.00"),
                                                new BigDecimal("2500000.00"),
                                                20,
                                                OffsetDateTime.now().plusDays(10),
                                                OffsetDateTime.now().plusDays(13),
                                                UUID.randomUUID(),
                                                "TOUR-IT-01",
                                                "Tour Integration Test Đà Nẵng",
                                                "Hà Nội",
                                                "Máy bay",
                                                "Khách sạn Biển Xanh",
                                                4,
                                                "Sân bay Nội Bài",
                                                "Sân bay Nội Bài",
                                                guideId));

                // 1. Tạo booking -> PENDING + Outbox BookingCreatedEvent
                CreateBookingRequest request = new CreateBookingRequest(
                                scheduleId,
                                List.of(new PassengerRequest("Nguyễn Văn Test", LocalDate.of(1995, 5, 10),
                                                PassengerType.ADULT, "079095001122", "MALE", "Việt Nam")),
                                "Sân bay Nội Bài",
                                "Nguyễn Văn Test",
                                "0909888777",
                                "it@example.com",
                                "MALE",
                                "Testcontainers IT");
                BookingVm created = bookingService.createBooking(touristId, request);
                assertThat(created.status()).isEqualTo(BookingStatus.PENDING);
                assertThat(created.passengerCount()).isEqualTo(1);
                assertThat(outboxEventRepository.findAll())
                                .anyMatch(e -> e.getAggregateId().equals(created.bookingId().toString())
                                                && "BookingCreatedEvent".equals(e.getEventType()));

                // 2. Saga: SeatReserved -> PAYMENT_PENDING -> PaymentSucceeded -> CONFIRMED
                Booking entity = bookingRepository.findById(created.bookingId()).orElseThrow();
                sagaDomainService.validateAndTransitionToSeatsReserved(entity);
                entity = bookingRepository.saveAndFlush(entity);
                assertThat(bookingRepository.findById(created.bookingId()).orElseThrow().getStatus())
                                .isEqualTo(BookingStatus.PAYMENT_PENDING);

                sagaDomainService.validateAndTransitionToConfirmed(entity);
                bookingRepository.saveAndFlush(entity);
                assertThat(bookingRepository.findById(created.bookingId()).orElseThrow().getStatus())
                                .isEqualTo(BookingStatus.CONFIRMED);

                // 3. Guide manifest + Check-in lưu bền vững xuống DB
                List<GuidePassengerVm> manifest = bookingService.getGuideScheduleManifest(guideId, scheduleId);
                assertThat(manifest).hasSize(1);
                assertThat(manifest.get(0).checkedIn()).isFalse();

                GuidePassengerVm checkedIn = bookingService.checkInPassenger(
                                guideId, new CheckInPassengerRequest(manifest.get(0).passengerId(), true));
                assertThat(checkedIn.checkedIn()).isTrue();
                assertThat(bookingService.getGuideScheduleManifest(guideId, scheduleId).get(0).checkedIn()).isTrue();

                // 4. Tạo đơn thứ 2 quá hạn giữ chỗ -> BookingExpiryScheduler tự hủy & nhả ghế
                BookingVm expiredCandidate = bookingService.createBooking(touristId, request);
                Booking expiredEntity = bookingRepository.findById(expiredCandidate.bookingId()).orElseThrow();
                expiredEntity.setExpiresAt(OffsetDateTime.now().minusMinutes(5));
                bookingRepository.saveAndFlush(expiredEntity);

                expiryScheduler.cancelExpiredBookings();

                Booking afterExpiry = bookingRepository.findById(expiredCandidate.bookingId()).orElseThrow();
                assertThat(afterExpiry.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        }
}
