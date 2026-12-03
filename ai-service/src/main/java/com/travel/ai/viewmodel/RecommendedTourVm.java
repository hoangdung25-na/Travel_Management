package com.travel.ai.viewmodel;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * ViewModel đại diện cho thông tin một Tour được AI đề xuất (camelCase chuẩn Frontend)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendedTourVm {

    @JsonProperty("tourId")
    @JsonAlias({"tour_id"})
    private UUID tourId;

    @JsonProperty("code")
    private String code;

    @JsonProperty("title")
    private String title;

    @JsonProperty("price")
    private BigDecimal price;

    @JsonProperty("pricePerAdult")
    @JsonAlias({"price_per_adult"})
    private BigDecimal pricePerAdult;

    @JsonProperty("bookingUrl")
    @JsonAlias({"booking_url"})
    private String bookingUrl;

    @JsonProperty("reason")
    private String reason;

    public BigDecimal getPricePerAdult() {
        return pricePerAdult != null ? pricePerAdult : price;
    }

    public BigDecimal getPrice() {
        return price != null ? price : pricePerAdult;
    }
}
