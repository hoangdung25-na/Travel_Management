package com.travel.ai.viewmodel;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.*;

/**
 * ViewModel đại diện cho thông tin lịch trình từng ngày trong bản tư vấn của AI (camelCase chuẩn Frontend)
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DayItineraryVm {

    @JsonProperty("day")
    private Integer day;

    @JsonProperty("title")
    private String title;

    @JsonProperty("activity")
    private String activity;

    @JsonProperty("description")
    @JsonAlias({"detail"})
    private String description;

    public String getDescription() {
        return (description != null && !description.isBlank()) ? description : activity;
    }

    public String getActivity() {
        return (activity != null && !activity.isBlank()) ? activity : description;
    }
}
