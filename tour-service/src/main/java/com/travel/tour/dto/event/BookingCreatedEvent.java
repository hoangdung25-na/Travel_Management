package com.travel.tour.dto.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.travel.common.kafka.event.AbstractEventPayload;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public class BookingCreatedEvent extends AbstractEventPayload {

    private UUID bookingId;
    private UUID scheduleId;
    private UUID tourScheduleId;
    private Integer requestedSeats;
    private Integer passengerCount;
    private String customerEmail;
    private BigDecimal totalPrice;
    private BigDecimal totalAmount;

    public UUID resolveScheduleId() {
        return scheduleId != null ? scheduleId : tourScheduleId;
    }

    public int resolveRequestedSeats() {
        if (requestedSeats != null && requestedSeats > 0) {
            return requestedSeats;
        }
        if (passengerCount != null && passengerCount > 0) {
            return passengerCount;
        }
        return 1;
    }

    public BigDecimal resolveTotalPrice() {
        return totalPrice != null ? totalPrice : totalAmount;
    }
}
