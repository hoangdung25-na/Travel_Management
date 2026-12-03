package com.travel.ai.viewmodel;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

import java.util.List;

/**
 * Structured Output ViewModel trả về bài tư vấn tour du lịch hoàn chỉnh của AI RAG (camelCase chuẩn Frontend)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TripRecommendationVm {

    @JsonProperty("introduction")
    private String introduction;

    @JsonProperty("recommendedTours")
    @JsonAlias({"recommended_tours"})
    private List<RecommendedTourVm> recommendedTours;

    @JsonProperty("detailedItinerary")
    @JsonAlias({"detailed_itinerary"})
    private List<DayItineraryVm> detailedItinerary;

    @JsonProperty("cached")
    private Boolean cached;
}
