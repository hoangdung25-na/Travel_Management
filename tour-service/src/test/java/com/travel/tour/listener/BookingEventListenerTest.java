package com.travel.tour.listener;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.travel.tour.entity.OutboxEventEntity;
import com.travel.tour.repository.OutboxEventRepository;
import com.travel.tour.service.SeatAllocationDomainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingEventListenerTest {

    @Mock
    private SeatAllocationDomainService seatAllocationDomainService;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    private BookingEventListener listener;

    @BeforeEach
    void setUp() {
        ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        listener = new BookingEventListener(seatAllocationDomainService, outboxEventRepository, objectMapper);
    }

    @Test
    @DisplayName("BookingCreatedEvent - Trừ đúng số chỗ requestedSeats và ghi TourSeatsReservedEvent vào Outbox")
    void handleBookingEvents_BookingCreated_ReservesSeatsAndSavesOutbox() {
        UUID bookingId = UUID.randomUUID();
        UUID scheduleId = UUID.randomUUID();

        String json = String.format(
                "{\"eventType\":\"BookingCreatedEvent\",\"bookingId\":\"%s\",\"scheduleId\":\"%s\",\"requestedSeats\":3,\"totalPrice\":13107500}",
                bookingId, scheduleId
        );

        when(seatAllocationDomainService.reserveSeats(bookingId, scheduleId, 3)).thenReturn(true);

        listener.handleBookingEvents(json);

        verify(seatAllocationDomainService, times(1)).reserveSeats(bookingId, scheduleId, 3);
        verify(seatAllocationDomainService, never()).releaseSeats(any(), any(), anyInt());

        ArgumentCaptor<OutboxEventEntity> captor = ArgumentCaptor.forClass(OutboxEventEntity.class);
        verify(outboxEventRepository, times(1)).save(captor.capture());
        assertThat(captor.getValue().getEventType()).isEqualTo("TourSeatsReservedEvent");
        assertThat(captor.getValue().getAggregateId()).isEqualTo(bookingId.toString());
        assertThat(captor.getValue().getPayload()).contains("TourSeatsReservedEvent");
    }

    @Test
    @DisplayName("BookingCancelledEvent - Hoàn trả lại đúng số chỗ vào lịch khởi hành")
    void handleBookingEvents_BookingCancelled_ReleasesSeats() {
        UUID bookingId = UUID.randomUUID();
        UUID scheduleId = UUID.randomUUID();

        String json = String.format(
                "{\"eventType\":\"BookingCancelledEvent\",\"bookingId\":\"%s\",\"tourScheduleId\":\"%s\",\"requestedSeats\":2,\"status\":\"CANCELLED\"}",
                bookingId, scheduleId
        );

        when(seatAllocationDomainService.releaseSeats(bookingId, scheduleId, 2)).thenReturn(true);

        listener.handleBookingEvents(json);

        verify(seatAllocationDomainService, times(1)).releaseSeats(bookingId, scheduleId, 2);
        verify(seatAllocationDomainService, never()).reserveSeats(any(), any(), anyInt());
    }
}

